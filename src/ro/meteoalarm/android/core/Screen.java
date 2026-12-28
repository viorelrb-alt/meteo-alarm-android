package ro.meteoalarm.android.core;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * The screens of Meteo Alarm Kindle, laid out for a phone. Portrait: the canvas is 758 units wide
 * like the Paperwhite's; the height follows the phone (at least BASE_H) and the extra room goes to
 * the current weather. From the top: clock, city and warnings, the temperature and icon, the
 * precipitation chart, tomorrow and the day after, three more days, sun / UV / pollen and the
 * status line. Landscape: the canvas is 758 units high and at least BASE_LW wide, in three
 * columns: the current weather (it takes the extra width), precipitation over sun / UV / pollen,
 * and the five days. Tablets (at least 600 dp on the short side): the screen split in two, the
 * weather now in one half and the boxes, drawn 20% larger, in the other; the short side is TAB
 * units.
 */
public final class Screen {
	public static final float W = 758, BASE_H = 1538, LH = 758, BASE_LW = 1560, TAB = 1091;

	/**
	 * How a screen PW x PH pixels shows the canvas: { scale, canvas width, canvas height, x offset,
	 * y offset }. Phones: portrait 758 units wide (the extra height goes to the weather now),
	 * landscape 758 high; tablets fill the screen with TAB units on the short side.
	 */
	public static float[] fit(float pw, float ph, boolean tablet) {
		float scale, cw, ch;
		if (tablet) {
			scale = Math.min(pw, ph) / TAB;
			return new float[] { scale, pw / scale, ph / scale, 0, 0 };
		}
		if (pw > ph) {
			scale = Math.min(ph / LH, pw / BASE_LW);
			cw = pw / scale;
			ch = LH;
			return new float[] { scale, cw, ch, 0, (ph - ch * scale) / 2 };
		}
		scale = pw / W;
		ch = ph / scale;
		if (ch < BASE_H) {
			scale = ph / BASE_H;
			ch = BASE_H;
		}
		return new float[] { scale, W, ch, (pw - W * scale) / 2, 0 };
	}

	// Inputs.
	public Weather w;
	public List<Warnings.Warn> warns;
	/** The earthquakes of the last 24 h in the country (EMSC), newest first. */
	public List<Quakes.Quake> quakes;
	public int pollenLvl = -1;
	/** European air quality index, -1 when unknown. */
	public int aqi = -1;
	public String pollenPlant = "";
	public Cities.City city;
	/** The neighbourhood or sector the location found, shown after the town (never kept as a town). */
	public String district = "";

	/** "Călărași, CL", or with the neighbourhood "Călărași, Zona 10 Nivele, CL". */
	public String place() {
		if (parcel != null) return parcel;
		if (city == null) return "";
		String l = city.label();
		if (district == null || district.length() == 0) return l;
		int k = l.lastIndexOf(", ");
		return k > 0 ? l.substring(0, k) + ", " + district + l.substring(k) : l + ", " + district;
	}
	public Texts T = new Texts(false);
	public boolean unitF, clk12;
	public Calendar now = Zone.now();
	public int batt = -1;
	/** v3.00: the connection, drawn left of the clock: -1 not shown, 0 none, 1 Wi-Fi, 2 mobile, 3 other. */
	public int net = -1;
	/** v3.80: the signal (0..4, -1 unknown) and the kind ("6" Wi-Fi 6, "5G"…) of the connection. */
	public int netLevel = -1;
	public String netTag = "";
	/** Where the clock (and the connection icon left of it) begins, in units. */
	private float clockLeft;
	public boolean charging, busy, offline;
	public long fetched;
	public String error = "";
	/** Why the last download failed ("no internet", "certificate error", "HTTP 503"...), empty after one that worked. */
	public String failReason = "";
	/** v2.288: the warnings feed did not answer (said in the update line). */
	public boolean warnsDown;
	/** Where the forecast came from when not Open-Meteo (MET Norway), shown after "updated". */
	public String source = "";
	/** Dark theme with the Claude app's colours; otherwise black and white like the Kindle. */
	public boolean dark;
	/** Looking for the phone's position (the locate button is drawn in the accent colour). */
	public boolean locating;
	/** Automatic location on; off: the locate button is gray. */
	public boolean autoLoc = true;
	/** Tablet layout (see fit). */
	public boolean tablet;
	/**
	 * Brightness: the vertical bar near the left edge (shown by the sun button or by sliding on the
	 * edge), with the dark / light theme button over it, and its level (0–1, the system's curve).
	 */
	public boolean brightBar;
	/** The theme follows the phone's light sensor (the button next to the sun is filled). */
	public boolean sensorTheme;
	/** The phone has a compass (rotation vector) / a light sensor; without one, its box is left out
	 * and its button grayed (Viorel 2026-11-04: the INCAR G3 tablet has neither). */
	public boolean hasCompass = true, hasLight = true;
	public float brightLevel = 0.5f;
	/** v2.211 (Viorel): the phone's automatic brightness is on: the bar's sun is yellow. */
	public boolean brightAuto;
	/**
	 * The bar's colours, from the phone's theme (Android 12+: its palette, so a pink theme gives a
	 * pink bar); otherwise the phone's usual light gray. The track is drawn half see-through.
	 */
	public int barFill = 0xFFE3E3E3, barTrack = 0xFF8A8686, barIcon = 0xFF1C1B1F;
	/** The bar and the theme button (x, y, w, h); set by draw. */
	public final float[] barArea = { 0, 0, 0, 0 }, btnMoon = { 0, 0, 0, 0 };

	/**
	 * Design audit (2026-11-23): a button's touch target, 104 canvas units across (48 dp on a phone
	 * 360 dp wide; the canvas is 758 units across the phone's short side). The round buttons of the
	 * bottom row stay 64 across but stand 104 apart (centre to centre), so each has its own target.
	 */
	public static final float TARGET = 104;

	// Buttons (x, y, w, h in canvas units), set by draw.
	public final float[] btnMenu = { 40, 24, 64, 64 }, btnCity = { 40, 0, 64, 64 }, btnTowns = { 0, 0, 0, 0 }, btnNav = { 0, 0, 0, 0 },
			btnLocate = { 40 + TARGET, 0, 64, 64 }, btnBright = { 40 + 2 * TARGET, 0, 64, 64 }, btnSensor = { 40 + 3 * TARGET, 0, 64, 64 },
			cityArea = { 40, 104, 380, 56 };
	/** Where the warning boxes are (for the swipe) and the first one shown; set by draw. */
	public final float[] warnArea = { 0, 0, 0, 0 };
	public int warnStart, warnBoxes;
	/** v2.313 (Viorel 24.12): the maps being downloaded ("Downloading 45%") and the town; null when none. */
	public String loadText, loadTown;

	/** How many download boxes start the row (0 or 1). */
	public int loadCount() {
		return loadText == null ? 0 : 1;
	}
	/** Where the hour boxes are (for the swipe) and the page shown; set by draw. */
	/** The rows moved by the finger: next hours, five days (landscape), info boxes, info grid (landscape). */
	public final Strip hours = new Strip(false), days = new Strip(false), info = new Strip(false), grid = new Strip(true),
			alerts = new Strip(false), rain = new Strip(false);

	public Strip[] strips() {
		return new Strip[] { hours, days, info, grid, alerts, rain, days2, tabs };
	}

	/**
	 * Farmer mode (v2.50): the hour boxes open a bubble with the farmer's details and the rain
	 * chart gives way to a row of hourly rain-chance boxes (in place of the five days). FARM is
	 * the farmer's forecast for the town (Open-Meteo; null when it has not come).
	 */
	public boolean farmer;
	/** Farmer mode (v2.70, Viorel 2026-11-07): one row of wide boxes, the hour and its rain together (phones). */
	public boolean farmMerged = true;
	/** The merged boxes were drawn in this frame: a tap on one shows the hour and its rain together. */
	public boolean mergedShown;
	/**
	 * Farmer mode (v2.60): the main screens moved sideways over the weather now, the town first
	 * and then one per parcel. PARCEL is the name of the parcel shown (null on the town's);
	 * PAGE / PAGES the dots under the line. NOW_AREA is where the finger swipes (x, y, w, h).
	 */
	public String parcel;
	public int page, pages;
	/** v2.150: how many of the main screens are towns (the first ones); the parcels follow. */
	public int townPages = 1;
	public final float[] nowArea = { 0, 0, 0, 0 };
	/**
	 * v2.355 (Viorel 26.12): for the help's rings, whole even when the page is scrolled and they are under the glass or lower
	 * than the screen: the weather now with the feels-like card, the warnings' row and the hours. Width 0: not on this screen.
	 */
	public final float[] nowFull = new float[4], alertsFull = new float[4], hoursFull = new float[4];
	/** v2.355: more room at the end of the page while a help runs, so its last parts can rise above the card (canvas units). */
	public float pageRoom;
	/** The "rain in the last 24 hours" box next to the sun button (x, y, w, h); set by draw. */
	public final float[] btnRain24 = { 0, 0, 0, 0 };
	/** The parcel's boxes drawn in the bottom row: { box index, x, y, w, h }; set by draw. */
	private final List<float[]> infoHits = new java.util.ArrayList<float[]>();
	/** v4.00: where the day boxes are { k, x, y, w, h }. */
	private final List<float[]> dayHits = new java.util.ArrayList<float[]>();
	private List<String> infoIds = new java.util.ArrayList<String>();
	public Farm.Data farm;
	/**
	 * v2.010 (Viorel): the parcel's crop (null: none chosen) and its line under the status title,
	 * e.g. "Rapiță · semănat 10 sept" ("" when none). With a crop the spray verdict also takes
	 * Delta-T and the cold into account, and the status adds the crop's disease.
	 */
	public Agro.Crop crop;
	public String cropLine = "";
	/**
	 * v2.020 (Viorel): the parcel's Statistics shown inside the main screen (portrait: under the
	 * status card, the boxes below hidden; landscape: in the left part, the glass narrower).
	 */
	public boolean statsOn;
	/**
	 * v2.100 (Viorel): the earthquake's information inside the main screen, in the same place as the
	 * Statistics (portrait: under the Feels like card, the boxes below hidden; landscape: at the left).
	 */
	public boolean quakeOn;
	/** v2.020: where the Statistics go (canvas units): x, top, width, bottom, the room above them that scrolls away (portrait). */
	public final float[] statsArea = new float[5];
	/** The hour and rain boxes drawn: { hour index, x, y, w, h } in canvas units; set by draw. */
	private final List<float[]> hourHits = new java.util.ArrayList<float[]>(), rainHits = new java.util.ArrayList<float[]>();
	/** The scale of the boxes being drawn (tablet: 1.2). */
	private float hs = 1;

	/** Canvas width: 758 in portrait, wider in landscape. */
	private float cw = W;
	/** v2.100: the canvas height of the frame being drawn. */
	private float ch0;

	private Gfx g;
	private Palette c = Palette.LIGHT;

	/** The colours of a theme, by role. */
	static final class Palette {
		final int page, ink, dim, line, band, card, btn, dry, snow, rain, accent, warnY, warnO, warnR, pillInk, bandInk;

		Palette(int... v) {
			page = v[0]; ink = v[1]; dim = v[2]; line = v[3]; band = v[4]; card = v[5]; btn = v[6]; dry = v[7];
			snow = v[8]; rain = v[9]; accent = v[10]; warnY = v[11]; warnO = v[12]; warnR = v[13]; pillInk = v[14]; bandInk = v[15];
		}

		// Kindle: black on white with grays; box titles white on a black band (the mockups);
		// orange and red codes are the darker gray.
		static final Palette LIGHT = new Palette(Gfx.WHITE, Gfx.BLACK, Gfx.GRAY5, Gfx.BLACK, Gfx.BLACK, Gfx.WHITE, Gfx.WHITE,
				Gfx.GRAYA, Gfx.GRAY5, Gfx.BLACK, Gfx.BLACK, Gfx.GRAYD, Gfx.GRAYA, Gfx.GRAYA, Gfx.BLACK, Gfx.WHITE);
		// Claude dark: warm charcoal page, boxes black inside with a cream outline and a cream title
		// band (light cream, Viorel 2026-10-31) with dark titles (Viorel's mockups); terracotta accent; the codes in muted real colours.
		static final Palette DARK = new Palette(0xFF262624, 0xFFFAF9F5, 0xFFA6A39A, 0xFFEFE6D2, 0xFFEFE6D2, 0xFF000000,
				0xFF30302E, 0xFF4F4E4A, 0xFFC2C0B6, 0xFFD97757, 0xFFD97757, 0xFFE3B341, 0xFFD97757, 0xFFD14D4D, 0xFF262624, 0xFF262624);
	}

	/** v3.52: a colour theme (16 colours, as Palette), null = Kindle / Claude dark. */
	public static int[] theme;

	private Palette pal() {
		return new Palette(theme != null ? theme : Theme.colors(dark));
	}

	// Middle of the weather icon's drawing inside its 200 x 200 file (icons/centru.txt).
	private static final String[] CENTRE = { "clear-day 24 24 177 177", "clear-night 38 38 144 163", "cloudy 26 59 174 136",
			"drizzle 26 21 174 158", "fog 25 28 176 176", "partly-day 8 8 183 157", "partly-night 31 24 183 157",
			"rain 26 17 174 179", "snow 26 17 174 182", "thunder 26 17 174 197" };

	/** Draws the screen on a canvas CW x CH: landscape when it is wider than high. */
	/**
	 * Design audit (2026-11-23): the phone's font size × the app's Aa (1 = as drawn); above 1 the
	 * small text of the screen grows (BoostGfx).
	 */
	public float textBoost = 1;

	public void draw(Gfx gfx, float cw, float ch) {
		g = textBoost > 1.01f ? new BoostGfx(gfx, Math.min(2.5f, textBoost)) : gfx;
		c = pal();
		this.cw = cw;
		ch0 = ch;
		updHead = false;
		updFloat = false;
		quakeArea[2] = 0;
		updAnim = false;
		hourHits.clear();
		rainHits.clear();
		infoHits.clear();
		dayHits.clear();
		mergedShown = false;
		bigIcon = null;
		precipArea[2] = 0;
		statsArea[2] = 0;
		wxArea[2] = 0;
		daysBox[2] = 0;
		infoBox[2] = 0;
		for (float[] b : wxChip) b[2] = 0;
		wxPlay[2] = 0;
		wxLine[2] = 0;
		parts = 0;
		nowArea[2] = 0;
		nowFull[2] = alertsFull[2] = hoursFull[2] = 0;
		helpArea[2] = 0;
		btnRain24[2] = 0;
		rain.area[2] = 0; // v2.052: no rain row hits left from a parcel's page
		hs = 1;
		if (nightClock) {
			drawNightClock(ch);
			return;
		}
		g.rect(0, 0, cw, ch, c.page);
		infoIds = new ArrayList<String>();
		// v5.33 (Viorel): the tablet in landscape takes the phone's landscape glass screen too.
		neo = true;
		btnFarm[2] = 0;
		pillArea[2] = 0;
		battArea[2] = 0;
		statusArea[2] = 0;
		if (neo) {
			// v5.30: the phones' three sheets of glass (the tablet as before).
			tagLow = statsLow = false;
			lowPages = 0;
			tabs.area[2] = 0;
			if (cw > ch) drawLandscape(ch);
			else drawPortrait(ch);
			barArea[2] = 0;
			btnMoon[2] = 0;
			if (layer == 1) return;
			if (brightBar) drawBrightBar(ch);
			sizeArea[2] = 0;
			if (sizeBar) drawSizeBar(ch);
			return;
		}
		pageS.area[2] = 0;
		btnMenu[0] = 40; btnMenu[1] = 24; btnMenu[2] = 64; btnMenu[3] = 64;
		button(btnMenu);
		for (int k = 0; k < 3; k++) g.roundRect(59, 43 + k * 12, 26, 3.5f, 1.75f, c.ink);
		// Refreshing is in the ⚙︎ menu and by pulling the screen down: the clock takes the corner.
		if (band > 0 && cw < ch && !tablet) drawBand();
		else {
			drawClock();
			// v5.03 (Viorel): phone landscape: the date on the clock's row, left of the connection icon.
			if (cw > ch && !tablet) rtext(false, fit(false, 26, Math.max(120, clockLeft - 40 - 560), T.date(now)), 30, clockLeft - 22, T.date(now), c.ink);
			else rtext(false, 26, 71, cw - 40, T.date(now), c.ink);
		}
		// v3.10 (Viorel): in landscape "FARMER MODE" sits at the bottom left, after the buttons.
		tagLow = cw > ch;
		statsLow = tagLow || tablet;
		btnStats[2] = 0;
		if (tablet) drawTablet(ch);
		else if (cw > ch) drawLandscape(ch);
		else drawPortrait(ch);
		barArea[2] = 0;
		btnMoon[2] = 0;
		if (brightBar) drawBrightBar(ch);
		sizeArea[2] = 0;
		if (sizeBar) drawSizeBar(ch);
	}

	/**
	 * The text-size bar (v2.10): shown by sliding near the right edge, on the left like the
	 * brightness one (Viorel's spec); over it the size in percent. SIZE_LEVEL 0–1 (TextSize 80–180 %).
	 */
	public boolean sizeBar;
	public float sizeLevel = 0.2f;
	public final float[] sizeArea = { 0, 0, 0, 0 };

	/** Only the text-size bar, on GFX over a page (SizeOverlay, v2.12). */
	public void drawSizeBarOnly(Gfx gfx, float ch) {
		g = gfx;
		c = pal();
		drawSizeBar(ch);
	}

	private void drawSizeBar(float ch) {
		float bw = 84, x = 50, bh = ch * 0.42f, gap = 24, top = (ch - bw - gap - bh) / 2, by = top + bw + gap;
		int ink = dark ? Gfx.WHITE : Gfx.BLACK, bg = dark ? Gfx.BLACK : Gfx.WHITE;
		g.roundRect(x, top, bw, bw, bw / 2, ink);
		g.roundRect(x + 7, top + 7, bw - 14, bw - 14, bw / 2 - 7, bg);
		// Only the value, no percent sign (Viorel v2.21).
		String pc = String.valueOf(Math.round((0.8f + sizeLevel) * 100));
		ctext(true, fit(true, 28, bw - 22, pc), top + bw / 2 - 15, x + bw / 2, pc, ink);
		sizeArea[0] = x; sizeArea[1] = by; sizeArea[2] = bw; sizeArea[3] = bh;
		int track = (barTrack & 0xFFFFFF) | 0x80000000;
		float f = bw + Math.max(0, Math.min(1, sizeLevel)) * (bh - bw);
		g.roundRect(x, by, bw, bh, bw / 2, track);
		g.roundRect(x, by + bh - f, bw, f, bw / 2, barFill);
		ctext(true, 28, by + bh - bw / 2 - 15, x + bw / 2, "A", barIcon);
		ctext(true, 46, by + bw / 2 - 25, x + bw / 2, "A", barIcon);
	}

	// --- v5.30 (Viorel's mockups): phones in three sheets of frosted glass ---------------------
	// Bottom: the page, moved up and down by the finger. Middle: the glass plate (portrait: a
	// rounded pane at the top with the date, "updated", the connection, the clock, ⚙︎ and the name,
	// in farmer mode the tabs; landscape: one plate shaped like an upside-down L with the header,
	// the warnings, the weather now and the battery). Top: the warning boxes and the floating
	// capsules at the bottom (the buttons, the farmer button, the battery).

	/** v5.30: the page (vertical), the farmer's tabs, the carousel of days 3–5. */
	public final Strip pageS = new Strip(true), tabs = new Strip(false), days2 = new Strip(false);
	/** v5.30: the main screens' tabs in farmer mode: the town first, then the parcels (a "+" follows). */
	public String[] tabNames;
	/** v5.30: one carousel step (units); the small farmer button; the status card. */
	public float days2Step;
	public final float[] btnFarm = { 0, 0, 0, 0 }, statusArea = { 0, 0, 0, 0 };
	/** v5.30: 1 = only the page (for the blurred copy under the glass); 0 = all. */
	public int layer;
	/** v5.30: the floating capsules (taps there are not the page's). */
	public final float[] pillArea = { 0, 0, 0, 0 };
	private final float[] battArea = { 0, 0, 0, 0 };
	private final List<float[]> tabHits = new ArrayList<float[]>();
	private int lastTabPage = -1;
	/** v5.30: the glass and the moving page are drawn (phones); the tablet keeps its layout. */
	private boolean neo;

	/** Draws through G moved by DX, DY (the page moved by the finger). */
	private static final class Shift implements Gfx {
		final Gfx g;
		final float dx, dy;

		Shift(Gfx g, float dx, float dy) {
			this.g = g;
			this.dx = dx;
			this.dy = dy;
		}

		public void rect(float x, float y, float w, float h, int c) {
			g.rect(x + dx, y + dy, w, h, c);
		}

		public void roundRect(float x, float y, float w, float h, float r, int c) {
			g.roundRect(x + dx, y + dy, w, h, r, c);
		}

		public void text(boolean b, float px, float top, float left, String t, int c) {
			g.text(b, px, top + dy, left + dx, t, c);
		}

		public float width(boolean b, float px, String t) {
			return g.width(b, px, t);
		}

		public void icon(String a, float x, float y, float w, float h, int c) {
			g.icon(a, x + dx, y + dy, w, h, c);
		}

		public void image(String a, int sx, int sy, int sw, int sh, float x, float y, float w, float h, float al) {
			g.image(a, sx, sy, sw, sh, x + dx, y + dy, w, h, al);
		}

		public void sprite(String a, int sx, int sy, int sw, int sh, float x, float y, float w, float h, int c, float al, float rot, float px, float py) {
			g.sprite(a, sx, sy, sw, sh, x + dx, y + dy, w, h, c, al, rot, px + dx, py + dy);
		}

		public void arc(float cx, float cy, float r, float st, float sw, float k, int c) {
			g.arc(cx + dx, cy + dy, r, st, sw, k, c);
		}

		public void poly(float[] xy, int c) {
			g.poly(move(xy), c);
		}

		public void frost(float[] xy, int tint, int edge) {
			g.frost(move(xy), tint, edge);
		}

		private float[] move(float[] xy) {
			float[] q = new float[xy.length];
			for (int k = 0; k < xy.length; k += 2) {
				q[k] = xy[k] + dx;
				q[k + 1] = xy[k + 1] + dy;
			}
			return q;
		}

		public void clip(float x, float y, float w, float h) {
			g.clip(x + dx, y + dy, w, h);
		}

		public void unclip() {
			g.unclip();
		}

		public void layerBegin(float x, float y, float w, float h) {
			g.layerBegin(x + dx, y + dy, w, h);
		}

		public void layerFade(float x, float y, float w, float h, boolean horizontal, float len, boolean start, boolean end) {
			g.layerFade(x + dx, y + dy, w, h, horizontal, len, start, end);
		}
	}

	/** The polygon XY (corners) with each corner rounded by R[k] (a quadratic curve), as points. */
	private static float[] roundPoly(float[] xy, float[] r) {
		int n = xy.length / 2, seg = 8;
		float[] out = new float[n * (seg + 1) * 2];
		int o = 0;
		for (int k = 0; k < n; k++) {
			float vx = xy[2 * k], vy = xy[2 * k + 1];
			float px = xy[2 * ((k + n - 1) % n)], py = xy[2 * ((k + n - 1) % n) + 1];
			float nx = xy[2 * ((k + 1) % n)], ny = xy[2 * ((k + 1) % n) + 1];
			float la = (float) Math.hypot(px - vx, py - vy), lb = (float) Math.hypot(nx - vx, ny - vy);
			float rr = Math.min(r[k], Math.min(la, lb) / 2);
			float ax = vx + (px - vx) / la * rr, ay = vy + (py - vy) / la * rr, bx = vx + (nx - vx) / lb * rr, by = vy + (ny - vy) / lb * rr;
			for (int s = 0; s <= seg; s++) {
				float t = s / (float) seg, u = 1 - t;
				out[o++] = u * u * ax + 2 * u * t * vx + t * t * bx;
				out[o++] = u * u * ay + 2 * u * t * vy + t * t * by;
			}
		}
		return out;
	}

	private static float[] roundRectPoly(float x, float y, float w, float h, float r) {
		return roundPoly(new float[] { x, y, x + w, y, x + w, y + h, x, y + h }, new float[] { r, r, r, r });
	}

	/** The glass's see-through tint and its thin edge. */
	private int frostTint() {
		// v2.180: the glass bars (top and the dock) take the theme's raised colour (bg_card_elevated).
		return (Theme.elev(dark) & 0xFFFFFF) | 0xE6000000;
	}

	private int frostEdge() {
		return c.line;
	}

	/** A sheet of frosted glass (not in the page's own copy). */
	private void frost(float[] xy) {
		if (layer != 1) g.frost(xy, frostTint(), frostEdge());
	}

	private int warnCount() {
		return loadCount() + warnGroups().size() + quakeBoxes().size();
	}

	/** v2.341 (Viorel): the door of a row that scrolls: the edge of the box that holds it, or of the screen (landscape: of the panel). */
	private float doorL, doorR;

	private float doorL(float x) {
		return doorR > doorL ? doorL / hs : x;
	}

	private float doorR(float x) {
		return doorR > doorL ? doorR / hs : x;
	}

	/**
	 * v2.340 (Viorel 25.12): a row that scrolls fades out at the edge where more boxes wait: the boxes themselves melt
	 * into transparent (a layer with a gradient), no strips of the page colour. Called inside the clip of the row,
	 * after layerBegin() (see fadeStart).
	 */
	private void fadeH(Strip st, float x, float y, float wd, float h) {
		float fw = Math.min(34, wd / 6);
		boolean on = st.max > 1 && fw >= 8;
		g.layerFade(x, y - 2, wd, h + 4, true, fw, on && st.scroll > 2, on && st.scroll < st.max - 2);
	}

	/** As fadeH(), for a column that scrolls up and down. */
	private void fadeV(Strip st, float x, float y, float wd, float h) {
		float fh = Math.min(34, h / 6);
		boolean on = st.max > 1 && fh >= 8;
		g.layerFade(x - 2, y, wd + 4, h, false, fh, on && st.scroll > 2, on && st.scroll < st.max - 2);
	}

	/** ⚙︎ at X, Y. */
	private void menuButton(float x, float y) {
		btnMenu[0] = x; btnMenu[1] = y; btnMenu[2] = HB; btnMenu[3] = HB;
		disc(btnMenu);
		// v2.210 (Viorel): a settings gear instead of the three lines; it turns for the first 3 s.
		float t = Math.max(0, Math.min(1, iconT));
		float e = 1 - (1 - t) * (1 - t) * (1 - t);
		gear(x + HB / 2, y + HB / 2, 19, e * 240, c.ink, discColor());
	}

	/** A gear of radius R at CX, CY turned by ROT degrees, its hole in HOLE. */
	private void gear(float cx, float cy, float r, float rot, int ink, int hole) {
		int n = 8;
		float[] xy = new float[n * 4 * 2];
		float ri = r * 0.74f, step = 360f / n;
		int k = 0;
		for (int i = 0; i < n; i++) {
			float a0 = rot + i * step;
			float[] as = { a0 - step * 0.30f, a0 - step * 0.17f, a0 + step * 0.17f, a0 + step * 0.30f };
			float[] rs = { ri, r, r, ri };
			for (int j = 0; j < 4; j++) {
				double a = Math.toRadians(as[j]);
				xy[k++] = cx + (float) Math.cos(a) * rs[j];
				xy[k++] = cy + (float) Math.sin(a) * rs[j];
			}
		}
		g.poly(xy, ink);
		float rh = r * 0.33f;
		g.arc(cx, cy, rh / 2, 0, 360, rh, hole);
	}

	/** v2.152 (Viorel): the round Localități button (the town icon), opens the towns screen. */
	private void townsButton(float x, float y) {
		btnTowns[0] = x; btnTowns[1] = y; btnTowns[2] = HB; btnTowns[3] = HB;
		disc(btnTowns);
		// v2.153 (Viorel): a locality, not a pin: two houses, a small one behind a bigger one.
		float cx = x + HB / 2, cy = y + HB / 2;
		house(cx - 11, cy + 11, 19, c.ink, 0);
		house(cx + 4, cy + 15, 26, c.ink, discColor());
	}

	/** v2.320 (Viorel 24.12, mockup): the round NAVIGATION button (a compass), left of the Towns button; opens NAVIGARE. */
	private void navButton(float x, float y) {
		btnNav[0] = x; btnNav[1] = y; btnNav[2] = HB; btnNav[3] = HB;
		disc(btnNav);
		float cx = x + HB / 2, cy = y + HB / 2, r = 22;
		g.arc(cx, cy, r, 0, 360, 4.2f, c.ink);
		float s = r * 0.62f, k = 0.707f;
		// the needle points north-east: a bright half and a dim half
		g.poly(new float[] { cx + s * k, cy - s * k, cx - s * 0.32f, cy - s * 0.1f, cx + s * 0.1f, cy + s * 0.32f }, c.ink);
		g.poly(new float[] { cx - s * k, cy + s * k, cx - s * 0.32f, cy - s * 0.1f, cx + s * 0.1f, cy + s * 0.32f }, c.dim);
	}

	/** A house W wide standing on BASE at its middle CX: a roof and the walls with a door; GAP: an edge of that colour round it (0: none). */
	private void house(float cx, float base, float w, int ink, int gap) {
		float h = w * 0.55f, rh = w * 0.5f, top = base - h - rh;
		if (gap != 0) {
			float e = 2.2f;
			g.poly(new float[] { cx - w * 0.62f - e, top + rh + e * 0.4f, cx, top - e * 1.2f, cx + w * 0.62f + e, top + rh + e * 0.4f }, gap);
			g.rect(cx - w / 2 - e, top + rh - 0.5f, w + 2 * e, h + e + 0.5f, gap);
		}
		g.poly(new float[] { cx - w * 0.62f, top + rh, cx, top, cx + w * 0.62f, top + rh }, ink);
		g.rect(cx - w / 2 + w * 0.06f, top + rh - 0.5f, w * 0.88f, h + 0.5f, ink);
		g.rect(cx - w * 0.12f, base - h * 0.58f, w * 0.24f, h * 0.58f, glass());
	}

	/** The marks of the hits drawn so far (to move those of the page with it). */
	private int[] hitMark() {
		return new int[] { hourHits.size(), rainHits.size(), infoHits.size(), dayHits.size() };
	}

	private static void moveList(List<float[]> l, int from, float dy) {
		for (int k = from; k < l.size(); k++) l.get(k)[2] += dy;
	}

	private static void copy(float[] from, float[] to) {
		System.arraycopy(from, 0, to, 0, 4);
	}

	/** Keeps area A (x, y, w, h) between TOP and BOT; nothing left: w 0. */
	private static void keepIn(float[] a, float top, float bot) {
		if (a[2] <= 0) return;
		float y0 = Math.max(a[1], top), y1 = Math.min(a[1] + a[3], bot);
		if (y1 <= y0) a[2] = 0;
		else {
			a[1] = y0;
			a[3] = y1 - y0;
		}
	}

	/** The page was drawn DY lower than it shows: its hits and rows move up with it. */
	private void pageHits(int[] m, float dy, float top, float bot) {
		moveList(hourHits, m[0], dy);
		moveList(rainHits, m[1], dy);
		moveList(infoHits, m[2], dy);
		moveList(dayHits, m[3], dy);
		copy(hours.area, hoursFull);
		hoursFull[1] += dy;
		nowFull[1] += dy;
		for (Strip st : new Strip[] { hours, days, days2, info, grid, rain })
			if (st.area[2] > 0) {
				st.area[1] += dy;
				keepIn(st.area, top, bot);
			}
		for (float[] a : new float[][] { nowArea, precipArea, btnStats, statusArea, wxArea, daysBox, infoBox, wxChip[0], wxChip[1], wxChip[2], wxPlay, wxLine, wxMe, wxLegArea })
			if (a[2] > 0) a[1] += dy;
		// v2.282 (Viorel's log 01.12): the layer column moves with the page too, or its taps missed.
		for (float[] a : wxBox)
			if (a[2] > 0) a[1] += dy;
		for (int j = 0; j < parts; j++) partArea[j][1] += dy;
		keepIn(nowArea, top, bot);
	}

	/** v5.30: a tap at X, Y is on the page (not on the glass or the capsules). */
	public boolean inPage(float x, float y) {
		if (!neo) return true;
		float[] a = pageS.area;
		if (a[2] <= 0 || x < a[0] || x > a[0] + a[2] || y < a[1] || y > a[1] + a[3]) return false;
		for (float[] b : new float[][] { pillArea, battArea, btnFarm, tabs.area, helpArea })
			if (b[2] > 0 && x >= b[0] - 8 && x <= b[0] + b[2] + 8 && y >= b[1] - 8 && y <= b[1] + b[3] + 8) return false;
		return true;
	}

	/** The section title: a number in a disc (parcels), the title, a line to the right and a hint at the end. */
	private float section(float x, float y, float wd, String num, String title, String hint) {
		float p = 23, tx = x, mid = y + 20;
		if (num != null) {
			g.roundRect(x, mid - 15, 30, 30, 15, mix(glass(), c.accent, dark ? 0.35f : 0.22f));
			ctext(true, 18, mid - 10, x + 15, num, c.ink);
			tx = x + 44;
		}
		float hw = hint != null ? g.width(false, 19, hint) : 0;
		float tp = fit(true, p, wd - (tx - x) - hw - 40, title);
		ltext(true, tp, mid - tp * 0.56f, tx, title, c.dim);
		float lx = tx + g.width(true, tp, title) + 18, rx = x + wd - (hint != null ? hw + 16 : 0);
		if (rx - lx > 20) g.rect(lx, mid - 1, rx - lx, 2, rule());
		if (hint != null) rtext(false, 19, mid - 11, x + wd, hint, c.dim);
		return y + 52;
	}

	/** v2.020: where the Statistics start on the page (canvas units, before scrolling). */
	private float statsY;

	/** v5.33 (Viorel): the feels-like card on the tablet is taller, its texts larger. */
	private float feelsH() {
		return tablet ? 120 : 88;
	}

	/**
	 * The feels-like card: feels like and high / low at the left, the sky and the wind at the right.
	 * v5.33: on the tablet larger; each text keeps to its half, so left and right never meet.
	 */
	private void feelsCard(float x, float y, float wd) {
		String[] d = T.describe(w.code, w.isDay);
		float k = feelsH() / 88, half = (wd - 60) / 2;
		card(x, y, wd, feelsH(), 24);
		float sp = skySize(36 * k, half, d[1]), fy = y + 12 * k;
		String hl = !Double.isNaN(w.tmax) && !Double.isNaN(w.tmin) ? T.hi + " " + t(w.tmax) + "° / " + T.lo + " " + t(w.tmin) + "°" : "";
		String wt = Double.isNaN(w.wind) ? "" : T.wind + " " + (Double.isNaN(w.windDir) ? "" : "NNE ") + (unitF ? Math.round(w.wind * 0.621371) + " mph" : Math.round(w.wind) + " km/h");
		float p2 = Math.min(fit(false, 28 * k, half, hl), fit(false, 28 * k, half - 28 * k * windRing * 2 - 16, wt));
		rtext(true, sp, fy - 2, x + wd - 24, d[1], c.ink);
		windLine(p2, fy + 38 * k, x + wd - 24);
		if (!Double.isNaN(w.feels)) ltext(true, sp, fy - 2, x + 24, feelsText(), c.ink);
		if (hl.length() > 0) ltext(false, p2, fy + 38 * k, x + 24, hl, c.dim);
	}

	/** v5.30: the parcel's boxes by section: soil and crops, risks and reports, the rest. */
	private List<String>[] parcelGroups() {
		List<String> all = infoBoxes(), soil = new ArrayList<String>(), risk = new ArrayList<String>(), rest = new ArrayList<String>();
		List<String> s = java.util.Arrays.asList("r24", "fWater", "pSoilM", "pSoilT", "fGdd"),
				r = java.util.Arrays.asList("fSpray", "fStorm", "fTrend", "uNws", "uDrought", "uFire", "uHail");
		for (String id : s) if (all.contains(id)) soil.add(id);
		for (String id : r) if (all.contains(id)) risk.add(id);
		for (String id : all) if (!s.contains(id) && !r.contains(id)) rest.add(id);
		@SuppressWarnings("unchecked")
		List<String>[] out = new List[] { soil, risk, rest };
		return out;
	}

	/** The page under the glass, from TOP, WD wide; NOW_H > 0: the weather now and the feels-like card first. Returns its bottom. */
	private float pageBody(float x, float top, float wd, float nowH) {
		float y = top;
		boolean pc = parcel != null && farmer;
		if (nowH > 0) {
			String[] d = T.describe(w.code, w.isDay);
			drawNowSplit(d[0], x, y, x + wd, y + nowH);
			setNow(x, y, wd, nowH);
			y += nowH + 6;
			feelsCard(x, y, wd);
			nowFull[0] = x; nowFull[1] = top; nowFull[2] = wd; nowFull[3] = nowH + 6 + feelsH();
			y += feelsH() + 26;
		}
		if (quakeOn && nowH > 0) {
			statsY = y - 8;
			return y;
		}
		if (pc) {
			float sh = drawStatus(x, y, wd);
			if (sh > 0) y += sh + 26;
		}
		if (pc && statsOn) {
			// v2.020: the Statistics follow (a view of the app over the page); nothing else under the status.
			statsY = y - 8;
			return y;
		}
		if (pc) y = statsCard(x, y, wd) + 26; // v2.021: right under the status
		y = section(x, y, wd, pc ? "1" : null, pc ? Tr.t("HOURLY WEATHER", "VREMEA PE ORE") : Tr.t("NEXT HOURS", "URMĂTOARELE ORE"),
				pc && farmMerged ? Tr.t("tap: soil details", "atinge: detalii sol") : null);
		// v2.051 (Viorel): the merged boxes only on a parcel's page; the town's page as in normal mode.
		if (pc && farmMerged) {
			drawMergedRow(x, y, wd, 286);
			y += 286;
		} else {
			chartFull = true;
			drawNextHours(x, y, wd, 264, false);
			chartFull = false;
			y += 264;
			// v2.052 (Viorel): the rain row only on a parcel's page; a town's page as in normal mode.
			if (pc) {
				drawRainRow(x, y + 16, wd, 198);
				y += 16 + 198;
			}
		}
		y = section(x, y + 26, wd, null, Tr.t("FIVE-DAY FORECAST", "PROGNOZA PE CINCI ZILE"), null);
		float dy0 = y;
		y = drawFiveDays(x, y, wd, nowH > 0) + 26;
		boxAt(daysBox, x, dy0, wd, y - 26 - dy0);
		if (pc) {
			List<String>[] gr = parcelGroups();
			if (!gr[0].isEmpty()) {
				y = section(x, y, wd, "2", Tr.t("SOIL AND CROPS", "STAREA SOLULUI ȘI CULTURI"), null);
				y = drawBoxRows(gr[0], x, y, wd) + 26;
			}
			if (!gr[1].isEmpty()) {
				y = section(x, y, wd, "3", Tr.t("PARCEL RISKS AND REPORTS", "RISCURI ȘI RAPOARTE PARCELĂ"), null);
				y = drawBoxRows(gr[1], x, y, wd) + 26;
			}
			y = section(x, y, wd, "4", Tr.t("WEATHER DETAILS", "DETALII METEO"), null);
			drawInfoStrip(gr[2], x, y, wd, 178);
		} else {
			y = section(x, y, wd, null, Tr.t("WEATHER DETAILS", "DETALII METEO"), null);
			drawInfoStrip(infoBoxes(), x, y, wd, 178);
		}
		boxAt(infoBox, x, y, wd, 178);
		y += 178;
		if (wxOn) {
			y = section(x, y + 26, wd, null, Tr.t("WEATHER MAP", "HARTĂ METEO"), null);
			y = drawWxMap(x, y, wd);
		}
		return y;
	}

	// --- v2.170 (Viorel): the weather map at the end of the page ------------------------------------

	/** The map is shown; its layer: 1 clouds, 2 temperatures, 3 rain; it rains near now or in the next 2 hours. */
	public boolean wxOn = true, wxRain;
	public int wxLayer = 2;
	/** The picture of the map (drawn by the app, "live:wxmap"): its size in pixels, 0 while there is none. */
	public int wxPicW, wxPicH;
	/** Where the map and its three buttons are (x, y, w, h), for the taps. */
	public final float[] wxArea = new float[4];
	/** v2.354: the whole five-day forecast and the row of weather details on the page (for the help's rings). */
	public final float[] daysBox = new float[4], infoBox = new float[4];

	private void boxAt(float[] a, float x, float y, float wd, float h) {
		a[0] = x * hs; a[1] = y * hs; a[2] = wd * hs; a[3] = h * hs;
	}
	public final float[][] wxChip = new float[3][4];
	/**
	 * v2.180 (Viorel): the hours under the map, played as an animation: their times (null while
	 * unknown), the current hour's place, the hour shown (-1 now), playing or not; where the play
	 * button and the hours' line are, for the taps.
	 */
	public String[] wxHours;
	public int wxNow = -1, wxFrame = -1;
	public boolean wxPlaying;
	public final float[] wxPlay = new float[4], wxLine = new float[4];
	/** v2.270: the compact legend's box in the map's picture, as parts of its width: left, width, height, distance from the bottom. */
	public final float[] wxLeg = new float[5];
	/** v2.280 (Viorel 01.12): the legend and the hours are open (while the hours play); folded they are a thin line. */
	public boolean wxWide;
	/** v2.280: where the legend's box is, for a tap that opens both boxes for a while. */
	public final float[] wxLegArea = new float[4];
	/** v2.280: the map's view (0 map, 1 satellite), the layer column is open, its rows (x, y, w, h) and their kinds. */
	public int wxStyle;
	public boolean wxBoxOpen;
	public final float[][] wxBox = new float[6][4];
	public final int[] wxBoxKind = new int[6];
	public static final int WB_CLOSE = 0, WB_SAT = 1, WB_MAP = 2, WB_CLOUD = 3, WB_TEMP = 4, WB_RAIN = 5, WB_OPEN = 6;
	/** v2.280: device pixels per dp over the screen's units (set by the view), for corners of the same size as on the other maps. */
	public float wxDpPx = 2.8f;

	/** v2.280: the row of the map's layer column under X, Y (WB_…), -1 none. */
	public int wxBoxAt(float x, float y) {
		if (!wxOn || wxArea[2] <= 0) return -1;
		for (int i = 0; i < wxBox.length; i++) {
			float[] b = wxBox[i];
			if (b[2] > 0 && x >= b[0] - 6 && x <= b[0] + b[2] + 10 && y >= b[1] && y <= b[1] + b[3]) return wxBoxKind[i];
		}
		return -1;
	}

	/** v2.280: the legend's box is under X, Y (a layer is on). */
	public boolean wxLegAt(float x, float y) {
		float[] b = wxLegArea;
		return wxOn && b[2] > 0 && x >= b[0] && x <= b[0] + b[2] && y >= b[1] && y <= b[1] + b[3];
	}

	/** A straight line from (X1, Y1) to (X2, Y2), W wide, with round ends. */
	private void wxLine(float x1, float y1, float x2, float y2, float w, int col) {
		float dx = x2 - x1, dy = y2 - y1, l = (float) Math.sqrt(dx * dx + dy * dy);
		if (l < 0.01f) return;
		float nx = -dy / l * w / 2, ny = dx / l * w / 2;
		g.poly(new float[] { x1 + nx, y1 + ny, x2 + nx, y2 + ny, x2 - nx, y2 - ny, x1 - nx, y1 - ny }, col);
		g.roundRect(x1 - w / 2, y1 - w / 2, w, w, w / 2, col);
		g.roundRect(x2 - w / 2, y2 - w / 2, w, w, w / 2, col);
	}

	/** v2.280: the icon of the layer column's row K at (CX, CY) in a row CW wide (a ring when in use, grey when Rain cannot be on). */
	private void wxBoxIcon(int k, float cx, float cy, float cw, int bg, boolean snowL) {
		boolean on = k == WB_SAT ? wxStyle == 1 : k == WB_MAP ? wxStyle == 0 : k == WB_CLOUD ? wxLayer == 1 : k == WB_TEMP ? wxLayer == 2 : k == WB_RAIN && wxLayer == 3;
		boolean off = k == WB_RAIN && !on && !wxRain;
		int col = off ? c.dim : on ? c.accent : c.ink;
		float r = cw * 0.24f, sw = 4.5f;
		if (on && k != WB_OPEN && k != WB_CLOSE) g.arc(cx, cy, cw / 2 - 8, 0, 360, 6, c.accent);
		if (k == WB_OPEN || k == WB_CLOSE) {
			float a = cw * 0.13f, d = k == WB_OPEN ? 1 : -1;
			wxLine(cx - a, cy - a * 0.5f * d, cx, cy + a * 0.5f * d, sw, c.dim);
			wxLine(cx, cy + a * 0.5f * d, cx + a, cy - a * 0.5f * d, sw, c.dim);
		} else if (k == WB_SAT) {
			// the globe: a circle, its meridian (an ellipse) and three parallels
			g.arc(cx, cy, r, 0, 360, sw, col);
			int n = 24;
			float[] e = new float[2 * n];
			for (int i = 0; i < n; i++) {
				double t = 2 * Math.PI * i / n;
				e[2 * i] = cx + (float) Math.cos(t) * r * 0.45f;
				e[2 * i + 1] = cy + (float) Math.sin(t) * r;
			}
			for (int i = 0; i < n; i++) wxLine(e[2 * i], e[2 * i + 1], e[(2 * i + 2) % (2 * n)], e[(2 * i + 3) % (2 * n)], sw * 0.8f, col);
			wxLine(cx - r, cy, cx + r, cy, sw * 0.8f, col);
			wxLine(cx - r * 0.85f, cy - r * 0.5f, cx + r * 0.85f, cy - r * 0.5f, sw * 0.8f, col);
			wxLine(cx - r * 0.85f, cy + r * 0.5f, cx + r * 0.85f, cy + r * 0.5f, sw * 0.8f, col);
		} else if (k == WB_MAP) {
			// a folded map in three panels
			float w = r * 2.1f, h = r * 1.7f, x0 = cx - w / 2, y0 = cy - h / 2, t = w / 3;
			float[] q = { x0, y0 + h * 0.12f, x0 + t, y0, x0 + 2 * t, y0 + h * 0.12f, x0 + w, y0, x0 + w, y0 + h * 0.88f, x0 + 2 * t, y0 + h, x0 + t, y0 + h * 0.88f, x0, y0 + h };
			for (int i = 0; i < 8; i++) wxLine(q[2 * i], q[2 * i + 1], q[(2 * i + 2) % 16], q[(2 * i + 3) % 16], sw * 0.8f, col);
			wxLine(x0 + t, y0, x0 + t, y0 + h * 0.88f, sw * 0.8f, col);
			wxLine(x0 + 2 * t, y0 + h * 0.12f, x0 + 2 * t, y0 + h, sw * 0.8f, col);
		} else if (k == WB_TEMP) {
			// a thermometer: stem and bulb
			float is = r * 2.2f, ix = cx - is / 2, iy = cy - is / 2;
			g.roundRect(cx - is * 0.13f, iy + is * 0.04f, is * 0.26f, is * 0.66f, is * 0.13f, col);
			g.roundRect(cx - is * 0.24f, iy + is * 0.52f, is * 0.48f, is * 0.48f, is * 0.24f, col);
		} else {
			float is = r * 2.4f;
			g.icon("icons/" + (k == WB_CLOUD ? "cloudy" : snowL ? "snow" : "rain") + ".png", cx - is / 2, cy - is / 2, is, is, col);
			if (off) wxLine(cx - r * 1.05f, cy + r * 1.05f, cx + r * 1.05f, cy - r * 1.05f, sw, c.dim);
		}
	}
	/** v2.270: when the map's buttons showed their names (0: not yet seen, they show them); the ‹ › button's place. */
	public long wxOpenAt;
	public final float[] wxMore = new float[4];

	/** v2.270: the map's buttons show their names (3 s after the map came on the screen or after ›). */
	public boolean wxNamesOpen() {
		return wxOpenAt == 0 || System.currentTimeMillis() - wxOpenAt < 3000;
	}

	/** v2.270: the ‹ › button at the end of the map's buttons is under X, Y. */
	public boolean wxMoreAt(float x, float y) {
		return wxOn && wxMore[2] > 0 && x >= wxMore[0] - 6 && x <= wxMore[0] + wxMore[2] + 10 && y >= wxMore[1] - 6 && y <= wxMore[1] + wxMore[3] + 6;
	}
	/**
	 * v2.240 (Viorel 2026-11-30, inventar §4): the phone's real position is known (the map shows
	 * its dot), the map is centred on it, the round "on me" button's place; WX_ME_KEY changes when
	 * the dot moves (the map is made again).
	 */
	public boolean wxMeKnown, wxOnMe;
	public String wxMeKey = "";
	public final float[] wxMe = new float[4];

	/**
	 * v2.240 (Viorel 2026-11-30, inventar §3): snow rather than rain: most of the wet hours from
	 * now to +2 h are snow (none wet then: most of the 12 hours').
	 */
	public boolean wxSnow() {
		if (w == null || w.wet.length == 0) return false;
		int sn = 0, rn = 0;
		for (int k = 0; k < Math.min(3, w.wet.length); k++)
			if (w.wet[k]) { if (w.snowy[k]) sn++; else rn++; }
		return sn + rn > 0 ? sn > rn : w.snowMaj;
	}

	/** v2.240: the name of the map's third layer: Snow when it snows, else Rain. */
	public String wxRainName() {
		return wxSnow() ? Tr.t("Snow", "Zăpadă") : Tr.t("Rain", "Ploi");
	}

	/** The map's card (the picture with its legend, made by the app) and the Clouds / Temperatures / Rain buttons over it. */
	private float drawWxMap(float x, float y, float wd) {
		// v2.242: the hours' bar floats on its bottom, the legend above it; v2.289: the map is this tall also with no layer.
		float h = Math.round(Math.min(wd * 1.25f, 860)); // v2.289 (Viorel 12.12): the same height with the layer on or off
		wxArea[0] = x * hs; wxArea[1] = y * hs; wxArea[2] = wd * hs; wxArea[3] = h * hs;
		if (wxPicW > 0 && wxPicH > 0) {
			g.roundRect(x, y, wd, h, 26, edge());
			g.image("live:wxmap", 0, 0, wxPicW, wxPicH, x + 1.5f, y + 1.5f, wd - 3, h - 3, 1);
		} else {
			card(x, y, wd, h, 26);
			String wait = Tr.t("Loading the map…", "Se încarcă harta…");
			ctext(false, 24, y + h / 2 - 14, x + wd / 2, wait, c.dim);
		}
		// v2.280 (Viorel 01.12): the layer buttons as on the Parcels map: a column at the left that
		// shows, folded, the view in use (map or satellite), the layer that is on (ringed) and ⌄;
		// open: ⌃, Satellite, Map, Clouds, Temperatures, Rain. A choice folds it; so do ⌃ and 5 s idle.
		float px = x + 16, py = y + 16, chH = 96;
		boolean me = wxMeKnown && wxPicW > 0;
		int barBg = dark ? mix(c.page, c.ink, 0.1f) : mix(c.page, Gfx.WHITE, 0.9f);
		for (float[] b : wxChip) b[2] = 0;
		wxMore[2] = 0;
		for (float[] b : wxBox) b[2] = 0;
		{
			float cw = 96, arH = 60;
			int[] kinds;
			if (wxBoxOpen) kinds = new int[] { WB_CLOSE, WB_SAT, WB_MAP, WB_CLOUD, WB_TEMP, WB_RAIN };
			else if (wxLayer == 0) kinds = new int[] { wxStyle == 1 ? WB_SAT : WB_MAP, WB_OPEN };
			else kinds = new int[] { wxStyle == 1 ? WB_SAT : WB_MAP, wxLayer == 1 ? WB_CLOUD : wxLayer == 2 ? WB_TEMP : WB_RAIN, WB_OPEN };
			float tot = 0;
			for (int k : kinds) tot += k == WB_OPEN || k == WB_CLOSE ? arH : cw;
			g.roundRect(px, py, cw, tot, cw / 2, edge());
			g.roundRect(px + 1.5f, py + 1.5f, cw - 3, tot - 3, cw / 2 - 1.5f, barBg);
			float ry = py;
			boolean snowL = wxSnow();
			for (int i = 0; i < kinds.length; i++) {
				int k = kinds[i];
				float rh = k == WB_OPEN || k == WB_CLOSE ? arH : cw;
				wxBoxKind[i] = k;
				wxBox[i][0] = px * hs; wxBox[i][1] = ry * hs; wxBox[i][2] = cw * hs; wxBox[i][3] = rh * hs;
				wxBoxIcon(k, px + cw / 2, ry + rh / 2, cw, barBg, snowL);
				ry += rh;
			}
		}

		// v2.240 (inventar §4): the round "on me" button at the right, under the layer buttons, only
		// when the phone's position is known; filled when the map is centred on the phone.
		wxMe[2] = 0;
		if (me) {
			float d = chH, bx = x + wd - 16 - d, by = py;
			g.roundRect(bx, by, d, d, d / 2, edge());
			g.roundRect(bx + 1.5f, by + 1.5f, d - 3, d - 3, d / 2 - 1.5f, wxOnMe ? c.accent : dark ? mix(c.page, c.ink, 0.1f) : mix(c.page, Gfx.WHITE, 0.9f));
			int ic = wxOnMe ? onAccent() : c.ink, bg = wxOnMe ? c.accent : dark ? mix(c.page, c.ink, 0.1f) : mix(c.page, Gfx.WHITE, 0.9f);
			float cx2 = bx + d / 2, cy2 = by + d / 2, r1 = 17, r2 = 12.5f;
			// a target: ring, dot and four short lines
			g.roundRect(cx2 - r1, cy2 - r1, 2 * r1, 2 * r1, r1, ic);
			g.roundRect(cx2 - r2, cy2 - r2, 2 * r2, 2 * r2, r2, bg);
			g.roundRect(cx2 - 6, cy2 - 6, 12, 12, 6, ic);
			g.rect(cx2 - 2, cy2 - r1 - 9, 4, 11, ic);
			g.rect(cx2 - 2, cy2 + r1 - 2, 4, 11, ic);
			g.rect(cx2 - r1 - 9, cy2 - 2, 11, 4, ic);
			g.rect(cx2 + r1 - 2, cy2 - 2, 11, 4, ic);
			wxMe[0] = bx * hs; wxMe[1] = by * hs; wxMe[2] = d * hs; wxMe[3] = d * hs;
		}
		// v2.242 (mockup 2): the hours' bar floats on the map's bottom, in frosted glass; no card under the map.
		wxPlay[2] = 0;
		wxLine[2] = 0;
		// v2.270 (Viorel 30.11, macheta 04): one row at the bottom: the compact legend (drawn in the map's
		// picture, at the left) and the hours (at the right), each half of the map's width.
		// v2.280 (Viorel 01.12): both boxes folded to a thin line; they open while the hours play.
		float rowH = 136, thinH = 84, gap2 = 12, half = (wd - 32 - gap2) / 2;
		float vh = wxWide ? rowH : thinH, vb = 16 + (rowH - vh) / 2;
		wxLeg[0] = 16 / (wd - 3); wxLeg[1] = half / (wd - 3); wxLeg[2] = vh / (wd - 3); wxLeg[3] = vb / (wd - 3);
		wxLeg[4] = wxWide ? 0 : 1;
		wxLegArea[0] = (x + 16) * hs; wxLegArea[1] = (y + h - 16 - rowH) * hs; wxLegArea[2] = (wxLayer > 0 ? half : 0) * hs; wxLegArea[3] = rowH * hs;
		if (wxLayer > 0 && wxHours != null && wxHours.length > 1 && wxPicW > 0) drawWxHours(x + 16 + half + gap2, y + h - vb - vh, half, vh);
		return y + h;
	}

	/**
	 * v2.180 (Viorel): under the map, a play button and the hours (6 before now, now, 6 after): the
	 * play button runs the hours one after another on the map; a tap on an hour shows that hour.
	 */
	private float drawWxHours(float x, float y, float wd, float h) {
		float d = h * (wxWide ? 0.64f : 0.62f);
		int glassBg = dark ? mix(c.page, c.ink, 0.1f) : mix(c.page, Gfx.WHITE, 0.9f);
		// v2.280 (Viorel 01.12): the same corners as the legend's box (16 dp, as on the other maps).
		float rad = Math.min(h / 2, 16 * wxDpPx / hs);
		g.roundRect(x, y, wd, h, rad, edge() & 0x00FFFFFF | 0xB0000000);
		g.roundRect(x + 1.5f, y + 1.5f, wd - 3, h - 3, rad - 1.5f, glassBg & 0x00FFFFFF | 0xD8000000);
		float bx = x + (h - d) / 2, by = y + (h - d) / 2;
		if (!wxWide) {
			// folded: a small ▶ and the line of the hours, nothing else; the whole box plays
			g.roundRect(bx, by, d, d, d / 2, c.accent);
			float cx = bx + d / 2, cy = by + d / 2, k = d / 80;
			g.poly(new float[] { cx - 11 * k, cy - 19 * k, cx + 19 * k, cy, cx - 11 * k, cy + 19 * k }, onAccent());
			float lx = bx + d + 18, rx = x + wd - 26, ly = y + h / 2;
			int n = wxHours.length, cur = wxFrame >= 0 ? wxFrame : wxNow;
			g.roundRect(lx - 4, ly - 5, rx - lx + 8, 10, 5, mix(glassBg, c.ink, 0.18f));
			if (cur >= 0 && n > 1) {
				float cxp = lx + cur * (rx - lx) / (n - 1);
				g.roundRect(lx - 4, ly - 5, cxp - lx + 8, 10, 5, c.accent);
				g.roundRect(cxp - 13, ly - 13, 26, 26, 13, c.accent);
				g.roundRect(cxp - 5, ly - 5, 10, 10, 5, glassBg);
			}
			float sl = Math.max(0, (136 - h) / 2);
			wxPlay[0] = x * hs; wxPlay[1] = (y - sl) * hs; wxPlay[2] = wd * hs; wxPlay[3] = (h + 2 * sl) * hs;
			wxLine[2] = 0;
			return y + h;
		}
		g.roundRect(bx, by, d, d, d / 2, c.accent);
		int on = onAccent();
		float cx = bx + d / 2, cy = by + d / 2, k = d / 80;
		if (wxPlaying) {
			g.rect(cx - 14 * k, cy - 17 * k, 10 * k, 34 * k, on);
			g.rect(cx + 4 * k, cy - 17 * k, 10 * k, 34 * k, on);
		} else g.poly(new float[] { cx - 11 * k, cy - 19 * k, cx + 19 * k, cy, cx - 11 * k, cy + 19 * k }, on);
		wxPlay[0] = bx * hs; wxPlay[1] = by * hs; wxPlay[2] = d * hs; wxPlay[3] = d * hs;
		int n = wxHours.length;
		// v2.270 (macheta 04): the line with the hours' ticks at the top, filled up to the hour shown with a
		// round mark; under it the first hour, "now" (or the hour shown) and the last one.
		String first = wxHours[0], last = wxHours[n - 1], nowS = Tr.t("now", "acum");
		float lx = bx + d + 18, rx = x + wd - 26, ly = y + h * 0.36f;
		int cur = wxFrame >= 0 ? wxFrame : wxNow;
		float step = (rx - lx) / (n - 1);
		g.roundRect(lx - 4, ly - 5, rx - lx + 8, 10, 5, mix(glassBg, c.ink, 0.18f));
		for (int j = 0; j < n; j++) g.rect(lx + j * step - 1.5f, ly + 9, 3, j == wxNow ? 16 : 11, j == wxNow ? c.ink : c.dim);
		float tt = Math.min(26, h * 0.2f), ty = y + h - 14 - tt;
		String mid0 = cur >= 0 && (wxFrame < 0 || wxFrame == wxNow) ? nowS : cur >= 0 ? wxHours[cur] : "";
		// the first and last hours only when they fit beside the middle label
		boolean ends = g.width(true, tt, first) + g.width(true, tt, last) + g.width(true, tt, mid0) + 30 < rx - lx + 12;
		if (ends) {
			ltext(true, tt, ty, lx - 6, first, c.dim);
			ltext(true, tt, ty, rx + 6 - g.width(true, tt, last), last, c.dim);
		}
		if (cur >= 0) {
			float cxp = lx + cur * step;
			g.roundRect(lx - 4, ly - 5, cxp - lx + 8, 10, 5, c.accent);
			g.roundRect(cxp - 17, ly - 17, 34, 34, 17, c.accent);
			g.roundRect(cxp - 7, ly - 7, 14, 14, 7, glassBg);
			String sh = cur != wxNow || wxFrame >= 0 && wxFrame != wxNow ? wxHours[cur] : nowS;
			float sw = g.width(true, tt, sh), fw = g.width(true, tt, first), lw2 = g.width(true, tt, last);
			float sx = ends ? Math.max(lx + fw + 6, Math.min(rx - lw2 - 6 - sw, cxp - sw / 2)) : Math.max(lx - 6, Math.min(rx + 6 - sw, cxp - sw / 2));
			ltext(true, tt, ty, sx, sh, c.ink);
		}
		wxLine[0] = (lx - 20) * hs; wxLine[1] = y * hs; wxLine[2] = (rx - lx + 40) * hs; wxLine[3] = h * hs;
		return y + h;
	}

	/** v2.180: the hour of the map's line under X, Y (its place in wxHours), -1 none. */
	public int wxHourAt(float x, float y) {
		if (wxLine[2] <= 0 || wxHours == null || wxHours.length < 2 || x < wxLine[0] || x > wxLine[0] + wxLine[2] || y < wxLine[1] || y > wxLine[1] + wxLine[3]) return -1;
		float lx = wxLine[0] + 20 * hs, rx = wxLine[0] + wxLine[2] - 20 * hs;
		int k = Math.round((x - lx) / (rx - lx) * (wxHours.length - 1));
		return Math.max(0, Math.min(wxHours.length - 1, k));
	}

	/** v2.180: the map's play button is under X, Y. */
	public boolean wxPlayAt(float x, float y) {
		return wxPlay[2] > 0 && x >= wxPlay[0] - 8 && x <= wxPlay[0] + wxPlay[2] + 8 && y >= wxPlay[1] - 8 && y <= wxPlay[1] + wxPlay[3] + 8;
	}

	/** v2.240: the map's "on me" button is under X, Y. */
	public boolean wxMeAt(float x, float y) {
		return wxOn && wxMe[2] > 0 && x >= wxMe[0] - 8 && x <= wxMe[0] + wxMe[2] + 8 && y >= wxMe[1] - 8 && y <= wxMe[1] + wxMe[3] + 8;
	}

	/** v2.170: the map's button under X, Y: 0 clouds, 1 temperatures, 2 rain; -1 none. */
	public int wxChipAt(float x, float y) {
		if (!wxOn || wxArea[2] <= 0) return -1;
		for (int k = 0; k < 3; k++) {
			float[] b = wxChip[k];
			if (b[2] > 0 && x >= b[0] && x <= b[0] + b[2] && y >= b[1] - 6 && y <= b[1] + b[3] + 6) return k;
		}
		return -1;
	}

	/**
	 * v5.30: tomorrow and the day after in one row; under them days 3–5: in portrait a carousel
	 * (it moves on by itself every 3 s, WeatherView), in landscape the three side by side.
	 */
	private float drawFiveDays(float x, float y, float wd, boolean carousel) {
		int n = Math.min(5, w.dayDates.size());
		days.area[2] = 0;
		days2.area[2] = 0;
		if (n == 0) return y;
		float gap = 16, bw1 = (wd - gap) / 2, h1 = 198;
		for (int k = 0; k < Math.min(2, n); k++) drawDayCardW(x + k * (bw1 + gap), y, bw1, h1, k, k == 0 ? T.day1 : T.day2);
		int m = n - 2;
		if (m <= 0) return y + h1;
		y += h1 + gap;
		float h2 = 176;
		if (!carousel || m < 3) {
			float bw = (wd - gap * 2) / 3;
			for (int j = 0; j < m; j++) drawDayMini(x + j * (bw + gap), y, bw, h2, j + 2);
			return y + h2;
		}
		float bw = (wd - 2 * gap) / 2.6f, step = bw + gap;
		days2Step = step;
		int reps = 120;
		float[] starts = new float[reps];
		for (int k = 0; k < reps; k++) starts[k] = k * step;
		days2.set(starts, (reps - 1) * step);
		days2.area[0] = x; days2.area[1] = y; days2.area[2] = wd; days2.area[3] = h2;
		float sc = days2.scroll;
		int first = (int) Math.floor(sc / step);
		float dl = doorL(x), dr = doorR(x + wd); // the door: the edge of the box or of the screen the row goes through
		g.clip(dl, y - 2, dr - dl, h2 + 4);
		g.layerBegin(dl, y - 2, dr - dl, h2 + 4);
		for (int j = first - 1; j <= first + 3; j++) {
			float bx = x + j * step - sc;
			if (bx + bw < dl - 4 || bx > dr + 4) continue;
			drawDayMini(bx, y, bw, h2, 2 + ((j % 3) + 3) % 3);
		}
		g.layerFade(dl, y - 2, dr - dl, h2 + 4, true, Math.min(34, (dr - dl) / 6), true, true); // the carousel is a circle: boxes wait on both sides
		g.unclip();
		return y + h2;
	}

	/** A smaller day box: the weekday, the icon with the high and the low, the sky. */
	private void drawDayMini(float left, float top, float bw, float h, int k) {
		dayHits.add(new float[] { k, left * hs, top * hs, bw * hs, h * hs });
		box(left, top, bw, h, 46);
		float cx = left + bw / 2;
		head(top, 46, cx, bw - 16, T.weekdayUp(w.dayDates.get(k), true), 0);
		String[] d = T.describe(w.dayCodes.get(k), true);
		String hi = t(w.dayHi.get(k)) + "°", lo = " / " + t(w.dayLo.get(k)) + "°";
		float ic = 58, hp = 50, lp, wh, wl;
		while (true) {
			lp = hp * 0.56f;
			wh = g.width(true, hp, hi);
			wl = g.width(false, lp, lo);
			if (ic + 8 + wh + wl <= bw - 20 || hp < 26) break;
			hp = hp * 93 / 100;
			ic = Math.max(36, ic * 95 / 100);
		}
		float gx = left + (bw - ic - 8 - wh - wl) / 2, my = top + 46 + 42;
		dayIcon(d[0], gx, my - ic / 2, ic);
		ltext(true, hp, my - hp * 0.56f, gx + ic + 8, hi, c.ink);
		ltext(false, lp, my - hp * 0.56f + (hp - lp) * 0.81f, gx + ic + 8 + wh, lo, c.dim);
		ctext(false, fit(false, 25, bw - 16, d[1]), top + h - 50, cx, d[1], c.ink);
	}

	/** Boxes in rows of three (a last two or one spread across), each 184 high; returns the bottom. */
	private float drawBoxRows(List<String> ids, float x, float y, float wd) {
		float gap = 16, h = 184;
		int i = 0;
		while (i < ids.size()) {
			int rem = ids.size() - i, per = rem == 4 || rem == 2 ? 2 : rem == 1 ? 1 : 3;
			float bw = (wd - gap * (per - 1)) / per, tp = 31;
			for (int j = 0; j < per; j++) {
				String id = ids.get(i + j);
				if (!id.equals("r24") && !xbox(id)) tp = fit(true, tp, bw - 16, infoTitle(id));
			}
			for (int j = 0; j < per; j++) {
				float bx = x + j * (bw + gap);
				int k = infoIds.size();
				infoIds.add(ids.get(i + j));
				// The sixth value marks a box outside the moving rows (it is always whole on the page).
				infoHits.add(new float[] { k, bx * hs, y * hs, bw * hs, h * hs, 1 });
				drawInfoBox(ids.get(i + j), bx, y, bw, h, tp);
			}
			i += per;
			y += h + gap;
		}
		return y - gap;
	}

	/** v5.30: "Statistics · PDF" as a wide card (a parcel's screen); returns its bottom. */
	private float statsCard(float x, float y, float wd) {
		float h = 72;
		btnStats[0] = x; btnStats[1] = y; btnStats[2] = wd; btnStats[3] = h;
		card(x, y, wd, h, 24);
		String s = Tr.t("STATISTICS · PDF", "STATISTICĂ · PDF"), sub = Tr.t("12 hours · day by day · PDF", "12 ore · zi cu zi · PDF");
		float p = fit(true, 24, wd * 0.5f, s);
		ltext(true, p, y + h / 2 - p * 0.56f, x + 24, s, c.dim);
		float sx = x + 24 + g.width(true, p, s) + 22;
		ltext(false, fit(false, 21, x + wd - 60 - sx, sub), y + h / 2 - 12, sx, sub, c.dim);
		float ax = x + wd - 34, ay = y + h / 2;
		g.poly(new float[] { ax - 6, ay - 11, ax - 1, ay - 11, ax + 7, ay, ax - 1, ay + 11, ax - 6, ay + 11, ax + 2, ay }, c.accent);
		return y + h;
	}

	// --- v5.30: STATUS OPERAȚIONAL (a parcel's screen, only when needed) ---------------------

	/** { level 0 red / 1 yellow / 2 green, verdict, factor, its threshold, then pairs of risk lines }; null: nothing to say. */
	private List<String> statusLines() {
		int i = farm == null ? -1 : farm.nowIndex(now);
		if (i < 0) return null;
		int s = spray(i);
		if (s < 0) return null;
		List<String> risks = new ArrayList<String>();
		// The rain of the next 24 hours: when it starts (or ends, when it rains now) and how much.
		int a = -1, b = -1;
		double sum = 0;
		for (int j = i; j < Math.min(farm.size(), i + 24); j++) {
			boolean wet = (!Double.isNaN(at(farm.precip, j)) && at(farm.precip, j) >= 0.1) || (!Double.isNaN(at(farm.prob, j)) && at(farm.prob, j) >= 40);
			if (wet) {
				if (a < 0) a = j;
				sum += nz(at(farm.precip, j));
				b = j + 1;
			} else if (a >= 0 && j - b >= 2) break;
		}
		if (a >= 0) {
			if (a == i && b > 0) risks.add(fill(Tr.t("Rain until {1} ({2})", "Ploaie până la {1} ({2})"), Texts.clock(farm.hourOf(Math.min(b, farm.size() - 1)), clk12), mm(sum)));
			else risks.add(fill(Tr.t("Rain from {1} ({2})", "Ploaie de la {1} ({2})"), Texts.clock(farm.hourOf(a), clk12), mm(sum)));
			risks.add(Tr.t("the treatment would be washed off the leaves", "soluția ar fi spălată de pe frunze"));
		}
		double lo = Double.NaN, slo = Double.NaN;
		int lk = -1;
		for (int j = i; j < Math.min(farm.size(), i + 24); j++) {
			if (!Double.isNaN(at(farm.temp, j)) && (Double.isNaN(lo) || at(farm.temp, j) < lo)) {
				lo = at(farm.temp, j);
				lk = j;
			}
			if (!Double.isNaN(at(farm.soilT, j)) && (Double.isNaN(slo) || at(farm.soilT, j) < slo)) slo = at(farm.soilT, j);
		}
		if (!Double.isNaN(lo) && (lo <= 3 || (!Double.isNaN(slo) && slo <= 0))) {
			boolean frost = lo <= 0;
			String v = deg(lo) + (!Double.isNaN(slo) ? ", " + fill(Tr.t("soil {1}", "sol {1}"), deg(slo), "") : "");
			risks.add(fill(frost ? Tr.t("FROST at {1} ({2})", "ÎNGHEȚ la {1} ({2})") : Tr.t("Hoarfrost risk at {1} ({2})", "Risc de BRUMĂ la {1} ({2})"), Texts.clock(farm.hourOf(lk), clk12), v));
			risks.add(Tr.t("protect sensitive crops", "protejează culturile sensibile"));
		}
		double[] st = Farm.storm(farm, i, 24);
		int sl = Farm.stormLevel(st[0]);
		if (sl >= 2) {
			risks.add(fill(Tr.t("Storm risk: {1}", "Risc de furtună: {1}"), stormWord(sl), "") + (st[1] >= 0 ? " · " + Texts.clock(farm.hourOf((int) st[1]), clk12) : ""));
			risks.add("CAPE " + Math.round(st[0]) + " J/kg");
		}
		// v2.010 (Viorel): with a crop, its disease when the leaves stay wet and warm long enough.
		if (crop != null) {
			int[] fr = Agro.fungalRun(farm, i, 48);
			int pc = Agro.diseasePct(crop, farm, i, 48, fr);
			if (pc >= 50) {
				risks.add(fill(Tr.t("{1} risk: {2}", "Risc de {1}: {2}"), crop.disease(), pc + "%"));
				if (fr[1] >= 0) risks.add(fill(Tr.t("{1} h of wet leaves from {2}", "{1} h de frunză udă de la {2}"), Integer.toString(fr[0]), Texts.clock(farm.hourOf(fr[1]), clk12)));
			}
		}
		if (s == 0 && risks.isEmpty()) return null;
		List<String> out = new ArrayList<String>();
		int[] wdw = sprayWindow(s == 0 ? i : i + 1, 24);
		String today = Farm.date(now, 0);
		boolean laterToday = wdw[0] > 0 && farm.hourOf(wdw[0]).length() > 0 && farm.time[wdw[0]].startsWith(today);
		if (s == 0) {
			out.add("2");
			out.add(wdw[1] > 0 ? fill(Tr.t("SPRAY NOW, UNTIL {1}", "STROPEȘTE ACUM, PÂNĂ LA {1}"), Texts.clock(farm.hourOf(wdw[1]), clk12), "") : Tr.t("GOOD FOR SPRAYING", "BUN DE STROPIT"));
			out.add(fill(Tr.t("Wind {1}, no rain now", "Vânt {1}, fără ploaie acum"), kmh(at(farm.wind, i)), ""));
			out.add(Tr.t("good: wind 3–15 km/h, gusts under 25, no rain", "bun: vânt 3–15 km/h, rafale sub 25, fără ploaie"));
		} else {
			out.add(s == 2 || s == 3 || s >= 6 ? "0" : "1");
			out.add(laterToday ? Tr.t("DON'T SPRAY NOW", "NU STROPI ACUM") : Tr.t("DON'T SPRAY TODAY", "NU STROPI AZI"));
			if (s == 3) {
				int p = (int) Math.round(nz(at(farm.prob, i)));
				out.add(fill(Tr.t("Active precipitation: rain {1}, {2}/h", "Precipitații active: ploaie {1}, {2}/h"), p + "%", mm(nz(at(farm.precip, i)))));
				out.add(Tr.t("over the spraying limit: 40% or 0.1 mm/h", "peste pragul de stropit: 40% sau 0,1 mm/h"));
			} else if (s == 2) {
				out.add(fill(Tr.t("Wind {1}, gusts {2}", "Vânt {1}, rafale {2}"), kmh(at(farm.wind, i)), Double.isNaN(at(farm.gust, i)) ? "–" : kmh(at(farm.gust, i))));
				out.add(Tr.t("over the limit: 15 km/h, gusts 25 km/h", "peste prag: 15 km/h, rafale 25 km/h"));
			} else if (s == 1) {
				out.add(fill(Tr.t("Wind too weak: {1}", "Vânt prea slab: {1}"), kmh(at(farm.wind, i)), ""));
				out.add(Tr.t("under 3 km/h the spray drifts unevenly", "sub 3 km/h stropirea nu se așază uniform"));
			} else if (s == 6) {
				out.add(fill(Tr.t("Too cold: {1}", "Prea frig: {1}"), deg(at(farm.temp, i)), ""));
				out.add(Tr.t("under 5 °C the treatment does not work", "sub 5 °C tratamentul nu acționează"));
			} else if (s == 7 || s == 8) {
				out.add(fill(Tr.t("Drop drying (ΔT): {1}", "Uscare picături (ΔT): {1}"), String.format(java.util.Locale.US, "%.1f", unitF ? Agro.deltaT(farm, i) * 9 / 5 : Agro.deltaT(farm, i)).replace('.', Tr.dot()) + "°", ""));
				out.add(s == 7 ? Tr.t("under 1.5 °C the drops stay wet and drift", "sub 1,5 °C picăturile rămân ude și derivă")
						: Tr.t("over 10.5 °C the drops dry in the air", "peste 10,5 °C picăturile se usucă în aer"));
			} else if (s == 4) {
				out.add(fill(Tr.t("Too hot: {1}", "Prea cald: {1}"), deg(at(farm.temp, i)), ""));
				out.add(Tr.t("over 28 °C the solution evaporates", "peste 28 °C soluția se evaporă"));
			} else {
				out.add(fill(Tr.t("Dry air: humidity {1}", "Aer uscat: umiditate {1}"), Math.round(nz(at(farm.hum, i))) + "%", ""));
				out.add(Tr.t("under 40% the drops dry before they settle", "sub 40% picăturile se usucă înainte să se așeze"));
			}
		}
		out.addAll(risks);
		return out;
	}

	private static String fill(String s, String a, String b) {
		return s.replace("{1}", a).replace("{2}", b);
	}

	/** v5.30: the status card at X, Y; returns its height (0: not needed, nothing drawn). */
	private float drawStatus(float x, float y, float wd) {
		statusArea[2] = 0;
		List<String> l = statusLines();
		if (l == null) return 0;
		int lvl = Integer.parseInt(l.get(0));
		int strong = lvl == 0 ? 0xFFD94848 : lvl == 1 ? 0xFFE3B341 : 0xFF4FAE6A;
		int nr = (l.size() - 4) / 2;
		float h = 64 + 52 + 20 + 70 + nr * 62 + 16;
		statusArea[0] = x; statusArea[1] = y; statusArea[2] = wd; statusArea[3] = h;
		g.roundRect(x, y, wd, h, 24, strong);
		card(x + 7, y, wd - 7, h, 24);
		String title = Tr.t("OPERATIONAL STATUS", "STATUS OPERAȚIONAL"), hint = cropLine == null ? "" : cropLine;
		float hp = fit(true, 21, wd * 0.5f, title), tw = g.width(true, hp, title), ph = hp * 1.45f, px = x + 26, py = y + 16;
		int chip = mix(glass(), strong, dark ? 0.32f : 0.24f);
		g.roundRect(px, py, tw + 26, ph, ph / 2, chip);
		// Design audit (2026-11-23): the label at least 4.5:1 on its chip (COD ROȘU was 3.7 in the dark).
		g.text(true, hp, py + (ph - hp * 1.12f) / 2 + 1, px + 13, title, chipInk(strong, chip));
		rtext(false, fit(false, 19, wd - tw - 90, hint), py + 6, x + wd - 22, hint, c.dim);
		float ty = y + 64, lx = x + 30, rw = wd - 52;
		ltext(true, fit(true, 36, rw, l.get(1)), ty, lx, l.get(1), c.ink);
		ty += 52;
		g.rect(lx, ty, rw, 2, rule());
		ty += 20;
		statusRow(lx, ty, rw, "1", l.get(2), l.get(3));
		ty += 70;
		for (int k = 0; k < nr; k++) {
			g.rect(lx, ty - 10, rw, 2, rule());
			statusRow(lx, ty, rw, "!", l.get(4 + 2 * k), l.get(5 + 2 * k));
			ty += 62;
		}
		return h;
	}

	private void statusRow(float x, float y, float wd, String mark, String a, String b) {
		g.roundRect(x, y + 2, 30, 30, 15, mix(glass(), c.accent, dark ? 0.3f : 0.2f));
		ctext(true, 17, y + 8, x + 15, mark, c.ink);
		ltext(true, fit(true, 25, wd - 46, a), y, x + 46, a, c.ink);
		ltext(false, fit(false, 20, wd - 46, b), y + 31, x + 46, b, c.dim);
	}

	/** v5.30: the status card at X, Y: the box of "fSpray" (its bubble: the next good window); -1 for none. */
	public int statusAt(float x, float y) {
		if (statusArea[2] <= 0 || x < statusArea[0] || x > statusArea[0] + statusArea[2] || y < statusArea[1] || y > statusArea[1] + statusArea[3]) return -1;
		return infoIds.indexOf("fSpray");
	}

	// --- v5.30: the tabs of farmer mode -------------------------------------------------------

	/** A sprout (the farmer's mark) centred at CX, CY, S high. */
	private void leaf(float cx, float cy, float s, int col) {
		g.rect(cx - s * 0.05f, cy - s * 0.05f, s * 0.1f, s * 0.55f, col);
		g.poly(leafPts(cx, cy + s * 0.05f, -1, s * 0.85f), col);
		g.poly(leafPts(cx, cy - s * 0.12f, 1, s), col);
	}

	private static float[] leafPts(float bx, float by, float dir, float s) {
		float tx = bx + dir * s * 0.42f, ty = by - s * 0.36f;
		float c1x = bx + dir * s * 0.02f, c1y = by - s * 0.32f, c2x = bx + dir * s * 0.42f, c2y = by - s * 0.02f;
		int n = 10;
		float[] o = new float[(2 * n + 2) * 2];
		int k = 0;
		for (int i = 0; i <= n; i++) {
			float t = i / (float) n, u = 1 - t;
			o[k++] = u * u * bx + 2 * u * t * c1x + t * t * tx;
			o[k++] = u * u * by + 2 * u * t * c1y + t * t * ty;
		}
		for (int i = 0; i <= n; i++) {
			float t = i / (float) n, u = 1 - t;
			o[k++] = u * u * tx + 2 * u * t * c2x + t * t * bx;
			o[k++] = u * u * ty + 2 * u * t * c2y + t * t * by;
		}
		return o;
	}

	/**
	 * v2.151 (Viorel): the tabs show in farmer mode (towns, parcels, "+"), and in the normal mode
	 * too when there are 2 or more towns (only the towns).
	 */
	public boolean tabsShown() {
		return tabNames != null && (farmer ? tabNames.length > 0 : tabNames.length >= 2);
	}

	/** The tabs (town, parcels, "+") as a row moved sideways, the current one marked. */
	private void drawTabs(float x, float y, float wd, float h) {
		tabs.area[2] = 0;
		tabHits.clear();
		if (!tabsShown()) return;
		int n = tabNames.length + (farmer ? 1 : 0); // the "+" (new parcel) only in farmer mode
		float gap = 12, p = fit(true, 24, 400, "Ag"), pad = 18, ic = 22;
		float[] ws = new float[n], starts = new float[n];
		float tot = 0;
		for (int k = 0; k < n; k++) {
			ws[k] = k == tabNames.length ? h + 8 : pad + ic + 10 + g.width(k == page, p, tabNames[k]) + pad;
			starts[k] = tot;
			tot += ws[k] + gap;
		}
		tot -= gap;
		tabs.set(starts, tot - wd);
		if (page != lastTabPage && page < n) {
			float sx = starts[page];
			if (sx < tabs.scroll) tabs.scroll = sx;
			else if (sx + ws[page] > tabs.scroll + wd) tabs.scroll = Math.min(tabs.max, sx + ws[page] - wd + 30);
			lastTabPage = page;
		}
		tabs.area[0] = x; tabs.area[1] = y; tabs.area[2] = wd; tabs.area[3] = h;
		float dl = doorL(x), dr = doorR(x + wd); // the door: the edge of the box or of the screen the row goes through
		g.clip(dl, y - 2, dr - dl, h + 4);
		g.layerBegin(dl, y - 2, dr - dl, h + 4);
		for (int k = 0; k < n; k++) {
			float bx = x + starts[k] - tabs.scroll;
			if (bx + ws[k] < dl - 4 || bx > dr + 4) continue;
			boolean sel = k == page;
			g.roundRect(bx, y, ws[k], h, h / 2, sel ? c.accent : edge());
			g.roundRect(bx + 2, y + 2, ws[k] - 4, h - 4, h / 2 - 2, sel ? mix(glass(), c.accent, dark ? 0.26f : 0.18f) : glass());
			int ink = sel ? (dark ? mix(c.accent, Gfx.WHITE, 0.45f) : mix(c.accent, Gfx.BLACK, 0.35f)) : c.ink;
			float mid = y + h / 2;
			if (k == tabNames.length) {
				g.rect(bx + ws[k] / 2 - 11, mid - 1.5f, 22, 3, c.ink);
				g.rect(bx + ws[k] / 2 - 1.5f, mid - 11, 3, 22, c.ink);
			} else {
				if (k < townPages) g.icon("icons/btn-city.png", bx + pad, mid - ic / 2, ic, ic, ink);
				else leaf(bx + pad + ic / 2, mid + 2, ic, ink);
				ltext(sel, p, mid - p * 0.56f, bx + pad + ic + 10, tabNames[k], ink);
			}
			tabHits.add(new float[] { k, bx, y, ws[k], h });
		}
		fadeH(tabs, dl, y, dr - dl, h);
		g.unclip();
	}

	/** v5.30: the tab at X, Y: 0 the town, 1.. the parcels, the parcels' count + 1 the "+"; -1 for none. */
	public int tabAt(float x, float y) {
		float[] a = tabs.area;
		if (a[2] <= 0 || x < a[0] || x > a[0] + a[2] || y < a[1] - 8 || y > a[1] + a[3] + 8) return -1;
		for (float[] b : tabHits) if (x >= b[1] && x <= b[1] + b[3]) return (int) b[0];
		return -1;
	}

	// --- v5.30: the floating capsules at the bottom ------------------------------------------

	private float footFb = -1, footBattR;
	private boolean footBatt;

	/**
	 * v2.111 (Viorel): the floating buttons drawn again on GFX (a layer over the earthquake's
	 * information, which scrolls under them): the capsule, and in portrait the battery.
	 */
	public void drawFoot(Gfx gfx) {
		if (footFb < 0 || !quakeOn || statsOn || nightClock) return;
		Gfx keep = g;
		g = gfx;
		capsules(footFb);
		if (footBatt) battery(footFb, footBattR, true);
		g = keep;
	}

	/** v2.112: the same over the earthquake's whole screen: the capsule and the battery in its own glass. */
	public void drawFootAll(Gfx gfx) {
		if (footFb < 0 || nightClock) return;
		Gfx keep = g;
		g = gfx;
		capsules(footFb);
		battery(footFb, cw - 24, true);
		g = keep;
	}

	/** v2.113: the height the brightness bar was last drawn for. */
	private float barCh;

	/** v2.113 (Viorel): the brightness bar over another layer (the earthquake's information or whole screen). */
	public void drawBarAll(Gfx gfx) {
		if (!brightBar || barCh <= 0 || nightClock) return;
		Gfx keep = g;
		g = gfx;
		drawBrightBar(barCh);
		g = keep;
	}

	/** v2.114 (Viorel): the earthquake window's own buttons: the sun (its brightness bar) and the theme. */
	public final float[] qBright = { 0, 0, 64, 64 }, qTheme = { 0, 0, 64, 64 }, qCaps = { 0, 0, 0, 0 };

	/** v2.114: the capsule with the sun and the theme (◐) from LEFT, its buttons' top at FB (canvas units). */
	public void drawQuakeCaps(Gfx gfx, float left, float fb, boolean barOn) {
		Gfx keep = g;
		g = gfx;
		qBright[0] = left + 12; qBright[1] = fb;
		qTheme[0] = left + 12 + TARGET; qTheme[1] = fb;
		float pl = left, pr = qTheme[0] + 64 + 12, ph = 64 + 14;
		qCaps[0] = pl; qCaps[1] = fb - 7; qCaps[2] = pr - pl; qCaps[3] = ph;
		frost(roundRectPoly(pl, fb - 7, pr - pl, ph, ph / 2));
		footButton("bright", qBright, barOn);
		footButton("theme", qTheme, false);
		g = keep;
	}

	/** v2.115: the sun icon (as on the sun button) at CX CY, R across 22 units, in INK. */
	public void drawSunIcon(Gfx gfx, float cx, float cy, int ink) {
		Gfx keep = g;
		g = gfx;
		sun(cx, cy, 22, ink);
		g = keep;
	}

	public int accent() {
		return c.accent;
	}

	/** v2.114: the battery in its capsule, its right edge at RIGHT; returns the capsule (x, y, w, h). */
	public float[] drawQuakeBattery(Gfx gfx, float fb, float right) {
		Gfx keep = g;
		g = gfx;
		battery(fb, right, true);
		g = keep;
		return battArea.clone();
	}

	/** v2.114: the earthquake window's brightness bar (no moon: the theme has its own button). */
	public void drawQuakeBar(Gfx gfx, float x, float y, float w, float h, float level) {
		Gfx keep = g;
		g = gfx;
		pill(x, y, w, h, true, level);
		g = keep;
	}

	/** v2.113: is X Y (canvas units) on the round moon button over the brightness bar? */
	public boolean onMoon(float x, float y) {
		float[] b = btnMoon;
		return brightBar && b[2] > 0 && x >= b[0] && x <= b[0] + b[2] && y >= b[1] && y <= b[1] + b[3];
	}

	/** v2.113: is X Y (canvas units) on the sun button? */
	public boolean onSun(float x, float y) {
		float[] b = btnBright;
		return b[2] > 0 && x >= b[0] && x <= b[0] + b[2] && y >= b[1] && y <= b[1] + b[3];
	}

	/** v2.112: is X Y (canvas units) on the battery? */
	public boolean onBattery(float x, float y) {
		float[] b = battArea;
		return b[2] > 0 && x >= b[0] && x <= b[0] + b[2] && y >= b[1] && y <= b[1] + b[3];
	}

	/** v2.111: is X Y (canvas units) on a floating button (capsule, farmer button, battery)? */
	public boolean onFoot(float x, float y) {
		for (float[] b : new float[][] { pillArea, battArea, btnFarm })
			if (b[2] > 0 && x >= b[0] && x <= b[0] + b[2] && y >= b[1] && y <= b[1] + b[3]) return true;
		return false;
	}

	/** The buttons' capsule (and the farmer button) from the left; returns where the row is free from. */
	private float capsules(float fb) {
		// v2.190 (Viorel): the names under the buttons for 3 seconds (at the start, or pulled up), then only the buttons.
		boolean lb = labelsShown();
		// v2.286 (Viorel 02.12): while the names show, the capsule widens (the buttons stand further apart)
		// so the names are large and whole; after, it goes back (SP: 0 closed ... 1 open, eased).
		float sp = labelsSpread();
		float lab = lb ? 34 : 0, bf = fb - lab;
		float step = TARGET;
		if (lb || sp > 0) {
			float need = 0;
			for (String n : footNames()) need = Math.max(need, g.width(false, 22, n) + 14);
			step = TARGET + sp * (Math.min(Math.max(need, TARGET), 150) - TARGET);
		}
		btnCity[0] = 40;
		btnLocate[0] = 40 + step;
		btnBright[0] = 40 + 2 * step;
		btnSensor[0] = 40 + 3 * step;
		btnLocate[1] = bf;
		btnBright[1] = bf;
		btnSensor[1] = bf;
		btnCity[1] = bf;
		float pl = btnCity[0] - 12, pr = btnSensor[0] + btnSensor[2] + 12, ph = btnCity[3] + 14 + lab;
		pillArea[0] = pl; pillArea[1] = bf - 7; pillArea[2] = pr - pl; pillArea[3] = ph;
		frost(roundRectPoly(pl, bf - 7, pr - pl, ph, ph / 2 > 40 ? 40 : ph / 2));
		g.roundRect(pl + (pr - pl) / 2 - 18, bf - 4, 36, 4, 2, mix(glass(), c.ink, dark ? 0.35f : 0.3f)); // the handle: pull up for the names
		footButton("city", btnCity, false);
		footButton("locate", btnLocate, autoLoc);
		footButton("bright", btnBright, brightBar);
		if (hasLight) footButton("sensor", btnSensor, sensorTheme);
		else buttonIcon("sensor", btnSensor[0] + 32, btnSensor[1] + 32, c.dim);
		if (lb) {
			String[] nm = footNames();
			float[][] bs = { btnCity, btnLocate, btnBright, btnSensor };
			float lp = 22;
			for (String n : nm) lp = Math.min(lp, fit(false, 22, step - 6, n));
			for (int k = 0; k < 4; k++) ctext(false, lp, bf + 64 + 6, bs[k][0] + bs[k][2] / 2, nm[k], c.ink);
		}
		btnFarm[2] = 0;
		float x = pr + 24;
		if (farmer) {
			btnFarm[0] = x; btnFarm[1] = fb - 3; btnFarm[2] = 70; btnFarm[3] = 70;
			frost(roundRectPoly(x, fb - 3, 70, 70, 35));
			g.roundRect(x + 5, fb + 2, 60, 60, 30, mix(glass(), c.accent, dark ? 0.4f : 0.3f));
			leaf(x + 35, fb + 36, 34, dark ? mix(c.accent, Gfx.WHITE, 0.5f) : mix(c.accent, Gfx.BLACK, 0.3f));
			x += 70 + 14;
		}
		return x;
	}

	/** The battery with its level (and "charging"), its right edge at RIGHT, on the row at FB; CAPSULE: in its own glass. Returns its left. */
	private float battery(float fb, float right, boolean capsule) {
		battArea[2] = 0;
		if (batt < 0) return right;
		String pc = batt + "%";
		float tw = g.width(true, 26, pc) + (charging ? 16 : 0), bw = 44 + 7 + tw, gy = fb + 22;
		float x0 = right - bw - (capsule ? 52 : 0);
		if (capsule) {
			float ph = btnCity[3] + 14;
			battArea[0] = x0; battArea[1] = fb - 7; battArea[2] = bw + 52; battArea[3] = ph;
			frost(roundRectPoly(x0, fb - 7, bw + 52, ph, ph / 2));
			right -= 26;
		}
		float gx = right - 44;
		g.rect(gx, gy, 40, 20, c.ink);
		g.rect(gx + 2, gy + 2, 36, 16, dark ? c.page : mix(c.page, Gfx.WHITE, 0.6f));
		g.rect(gx + 5, gy + 5, Math.max(2, batt * 30 / 100), 10, c.ink);
		g.rect(gx + 40, gy + 6, 4, 8, c.ink);
		float l = rtext(true, 26, gy - 4, gx - 7, pc.trim(), c.ink);
		if (charging) g.icon("icons/bolt.png", l - 16, gy + 2, 11, 17, c.ink);
		return x0;
	}

	/** "updated 12:34" with its refresh mark, its right edge at RIGHT and its middle at MID; returns its left. */
	private float updatedAt(float right, float mid, float max) {
		updArea[2] = 0;
		String upd = "";
		boolean bold = false;
		if (busy) upd = T.updating;
		else if (fetched > 0) {
			Calendar cal = Zone.now();
			cal.setTimeInMillis(fetched);
			String when = Texts.clock(String.format("%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)), clk12);
			upd = T.updated + " " + when + (source.length() > 0 && !source.equals("Open-Meteo") ? " · " + source : "");
			if (offline) {
				upd = "! " + T.noData + " " + when + (failReason.length() > 0 ? " · " + failReason : "");
				bold = true;
			}
		}
		if (upd.length() == 0 || max < 60) return right;
		float up = fit(bold, 24, max - 30, upd), tw = g.width(bold, up, upd), x = right - tw;
		ltext(bold, up, mid - up * 0.56f, x, upd, bold ? c.ink : c.dim);
		refreshIcon(x - 16, mid, up * 0.42f, bold ? c.ink : c.accent);
		updArea[0] = x - 34; updArea[1] = mid - 30; updArea[2] = tw + 40; updArea[3] = 60;
		return x - 32;
	}

	// --- v5.30: portrait ------------------------------------------------------------------------

	private void drawPortrait(float ch) {
		doorL = 0; doorR = cw; // the rows that scroll go through the edges of the screen
		float fb = ch - 84;
		statsArea[2] = 0;
		for (Strip st : strips()) st.area[2] = 0;
		pageS.area[2] = 0;
		warnArea[2] = 0;
		statusArea[2] = 0;
		btnStats[2] = 0;
		// Without a camera band the band's row is drawn at the top of the glass all the same.
		boolean own = band <= 0;
		float sb = band, sl = lift;
		if (own) {
			band = 64;
			lift = sl + 70;
		}
		float hy = lift - 22, paneTop = lift - band + 2, rowY = 24 + hy;
		float y = rowY + HB + 8, tabsY = y;
		boolean tabsOn = tabsShown();
		if (tabsOn) y += 54 + 14;
		int nw = w == null ? 0 : warnCount();
		// v2.242 (Viorel's mockup 3): the glass stops under the towns' row; the warning boxes are drawn
		// on the page (with the temperature), in two lines, and go up under the glass with it.
		float paneBot = y;
		float boxH = 104;
		Gfx g0 = g;
		if (w != null) {
			// v5.33: the tablet (wider page) gets a taller weather now.
			float nowH = tablet ? 470 : 330 + Math.min(150, Math.max(0, ch - BASE_H) * 0.5f);
			float top = paneBot + 18;
			int[] m = hitMark();
			// Nothing of the page above the glass's rounded top.
			g.clip(0, paneTop + 26, cw, ch + 400);
			g = new Shift(g0, 0, -pageS.scroll);
			statsY = -1;
			if (nw > 0) {
				// the room at the right: the floating "updated" round button
				boxH = drawWarnBoxes(40, top, cw - 80 - 104, tablet ? 3 : 2, 1, true) - top;
				alerts.area[1] -= pageS.scroll;
				warnArea[1] -= pageS.scroll;
				copy(alerts.area, alertsFull);
				if (alerts.area[1] < paneBot) alerts.area[2] = 0; // under the glass: not tapped
				top += boxH + 22;
			}
			float bot = pageBody(40, top, cw - 80, nowH);
			noteLowY = top + nowH - 4; // the notice about the warnings feed: its bottom, in the gap above the feels-like card
			g = g0;
			g.unclip();
			if ((statsOn || quakeOn) && statsY > 0) {
				// v2.020: the page moves up as the Statistics scroll, until they reach the glass.
				pageS.set(new float[0], Math.max(0, statsY - paneBot));
				// v2.111 (Viorel): the earthquake's information goes down to the bottom, under the floating buttons.
				statsArea[0] = 40; statsArea[1] = paneBot; statsArea[2] = cw - 80; statsArea[3] = quakeOn && !statsOn ? ch : fb - 16; statsArea[4] = Math.max(0, statsY - paneBot);
			} else pageS.set(new float[0], bot + (helpOn() ? 170 : 110) + pageRoom - ch); // the page's end rises above the (?)
			pageS.area[0] = 0; pageS.area[1] = paneBot; pageS.area[2] = cw; pageS.area[3] = ch - paneBot;
			pageHits(m, -pageS.scroll, paneBot, ch);
		}
		if (layer == 1) {
			band = sb;
			lift = sl;
			return;
		}
		frost(roundRectPoly(16, paneTop, cw - 32, paneBot - paneTop, 34));
		drawBand();
		updArea[2] = 0;
		band = sb;
		lift = sl;
		menuButton(40, rowY);
		townsButton(cw - 40 - HB, rowY);
		navButton(cw - 40 - HB - 16 - HB, rowY);
		float lw = cw - 138 - 40 - HB - 16 - HB - 16;
		String label = headName(lw);
		float lp = fit(true, 40, lw, label);
		ltext(true, lp, rowY + HB / 2 - lp * 0.5f, 138, label, c.ink);
		cityArea[0] = 138; cityArea[1] = rowY; cityArea[2] = Math.max(200, g.width(true, lp, label)); cityArea[3] = 64;
		if (tabsOn) {
			doorL = 16; doorR = cw - 16; // the towns' row: the edges of the glass that holds it
			drawTabs(40, tabsY, cw - 80, 54);
			doorL = 0; doorR = cw;
		}
		else tabs.area[2] = 0;
		if (w == null) {
			String msg = error.length() > 0 ? error : T.loading;
			float p = fit(true, 40, cw - 118, msg);
			ctext(true, p, paneBot + 200, cw / 2, msg, c.ink);
		}
		// v2.190 (Viorel): "updated" floats under the glass, at the right; v2.242: beside the warnings' row.
		updFloat = true;
		float upMid = nw > 0 ? paneBot + 18 + boxH / 2 : paneBot + 14 + 26;
		floatUpdated(cw - 40, upMid);
		// v2.230 (Viorel): left; v2.242: under the warnings. v2.342 (Viorel 25.12): it goes up with the page, with the warnings it sits under,
		// and is gone once that box is under the glass (no box seen, no button); with no warnings it stays on the row of "updated"
		float qMid = nw > 0 ? paneBot + 18 + boxH + 22 + 30 - pageS.scroll : upMid;
		if (nw > 0 && qMid - 26 < paneBot) quakeArea[2] = 0;
		else quakeButton(40, qMid, cw / 2f - 60);
		capsules(fb);
		battery(fb, cw - 24, true);
		// v2.353 (Viorel, mockup v4): the (?) right above the battery
		if (helpOn()) helpButton(battArea[2] > 0 ? battArea[0] + battArea[2] / 2 : cw - 24 - 60, battArea[2] > 0 ? fb - 7 - 10 - 26 : fb + 32);
		footFb = fb;
		footBattR = cw - 24;
		footBatt = true;
		drawNote(fb);
	}

	// --- v5.30: landscape --------------------------------------------------------------------------

	private void drawLandscape(float ch) {
		doorL = 0; doorR = 0;
		float fb = ch - 84;
		for (Strip st : strips()) st.area[2] = 0;
		pageS.area[2] = 0;
		warnArea[2] = 0;
		statusArea[2] = 0;
		btnStats[2] = 0;
		// v5.33 (Viorel): on the tablet the screen in 5 columns: the sheet with the weather now the right 2.
		float zL = Math.round(cw * (tablet ? 0.6f : 0.52f)), bandB = 118, lx = 40, lw = zL - 14 - lx;
		doorL = 0; doorR = zL; // the left column: from the edge of the screen to the glass of the right column
		// v2.020 (Viorel): with the Statistics in the left part the glass is narrower (about a third).
		boolean st = statsOn && parcel != null && farmer;
		statsArea[2] = 0;
		if (st) {
			zL = Math.round(cw * (tablet ? 0.70f : 0.68f));
			lw = zL - 14 - lx;
		}
		// v2.100: the earthquake's information in the left part, the glass as it is.
		boolean qk = quakeOn && !st;
		if (st || qk) {
			statsArea[0] = lx; statsArea[1] = bandB + 14; statsArea[2] = lw; statsArea[3] = qk ? ch : fb - 16; statsArea[4] = 0;
		}
		Gfx g0 = g;
		if (w != null && !st && !qk) {
			int[] m = hitMark();
			g.clip(0, 30, cw, ch);
			g = new Shift(g0, 0, -pageS.scroll);
			float bot = pageBody(lx, bandB + 18, lw, 0);
			g = g0;
			g.unclip();
			pageS.set(new float[0], bot + 100 + pageRoom - ch);
			pageS.area[0] = 0; pageS.area[1] = bandB; pageS.area[2] = zL; pageS.area[3] = ch - bandB;
			pageHits(m, -pageS.scroll, bandB, ch);
		}
		if (layer == 1) return;
		doorL = zL; doorR = cw - 16; // the right column: the glass panel
		float r = 32, x0 = 16, x1 = cw - 16, y0 = lift + 2, y1 = ch - 8;
		frost(roundPoly(new float[] { x0, y0, x1, y0, x1, y1, zL, y1, zL, bandB, x0, bandB }, new float[] { r, r, r, r, 22, r }));
		float by = (lift + 2 + bandB) / 2 - HB / 2;
		menuButton(34, by);
		// The right end of the header: "updated", the date, the connection, the clock.
		drawClock();
		float dp = 26, dr = clockLeft - 22;
		String dt = T.date(now);
		float dl = rtext(false, dp, 54 - dp * 0.56f, dr, dt, c.ink);
		// v2.162 (Viorel): "updated" moved to the bottom row, next to the battery.
		float ul = dl;
		// v2.152 (Viorel): the Localități button at the band's right end, before the L corner.
		// v2.160 (Viorel): bigger, inside the narrow band, ending before the L corner.
		float tx = Math.min(zL - 14 - HB, ul - 30 - HB);
		townsButton(tx, by);
		navButton(tx - 14 - HB, by);
		float nw = tx - 14 - HB - 16 - 134;
		String label = headName(nw);
		float lp = fit(true, 40, nw, label);
		ltext(true, lp, by + HB / 2 - lp * 0.5f, 134, label, c.ink);
		cityArea[0] = 134; cityArea[1] = by; cityArea[2] = Math.max(200, g.width(true, lp, label)); cityArea[3] = 64;
		float rx = zL + 18, rw = x1 - 22 - rx;
		if (w == null) {
			String msg = error.length() > 0 ? error : T.loading;
			ctext(true, fit(true, 40, cw - 200, msg), 330, cw / 2, msg, c.ink);
			updArea[2] = 0;
		} else {
			float wt = bandB + 16, wb = drawWarnBoxes(rx, wt, rw, 2, 1);
			copy(alerts.area, alertsFull);
			float nowTop = wb > 0 ? wb + 10 : wt, fy = fb - 14 - feelsH();
			String[] d = T.describe(w.code, w.isDay);
			if (tablet || st) drawNowRows(d[0], rx, nowTop, rx + rw, fy - 4);
			else drawNowSplit(d[0], rx, nowTop, rx + rw, fy - 4);
			setNow(rx, nowTop, rw, fy - nowTop);
			feelsCard(rx, fy, rw);
			nowFull[0] = rx; nowFull[1] = nowTop; nowFull[2] = rw; nowFull[3] = fy + feelsH() - nowTop;
			// v2.200 (Viorel): "updated" floats under the clock, at the right.
			updFloat = true;
			floatUpdated(cw - 40, 100);
			quakeButton(rx, 100, rw / 2f - 20); // v2.230 (Viorel): at the start of the right column, same row
		}
		float free = capsules(fb), bl = battery(fb, x1 - 24, false);
		// v2.353: no room above the battery here: the (?) on its row, at its left
		if (helpOn()) {
			helpButton(bl - 14 - 26, fb + 32);
			bl -= 14 + 52;
		}
		footFb = fb;
		footBatt = false;
		// v2.200 (Viorel): the towns' tabs over the L sheet, up to near the battery.
		if (tabsShown()) {
			float dl0 = doorL, dr0 = doorR;
			doorL = 0; doorR = 0;
			drawTabs(free, fb + 7, bl - 24 - free, 54);
			doorL = dl0; doorR = dr0;
		}
		else tabs.area[2] = 0;
		drawNote(fb);
	}


	/** Landscape: the five days as a row moved sideways (as many as fit, the next one peeking in). */
	private void drawDaysRow(float x, float top, float wd, float h) {
		int n = Math.min(5, w.dayDates.size());
		if (n == 0) return;
		float gap = 14, peek = peekW;
		int per = Math.max(2, Math.min(3, (int) ((wd - peek + gap) / (180 + gap))));
		float dw = (wd - peek - per * gap) / per, step = dw + gap;
		float[] starts = new float[n];
		for (int k = 0; k < n; k++) starts[k] = k * step;
		days.set(starts, n * step - gap - wd);
		days.area[0] = x; days.area[1] = top; days.area[2] = wd; days.area[3] = h;
		float dl = doorL(x), dr = doorR(x + wd); // the door: the edge of the box or of the screen the row goes through
		g.clip(dl, top - 2, dr - dl, h + 4);
		g.layerBegin(dl, top - 2, dr - dl, h + 4);
		for (int k = 0; k < n; k++) {
			float bx = x + k * step - days.scroll, cx = bx + dw / 2;
			if (bx + dw < dl - 4 || bx > dr + 4) continue;
			dayHits.add(new float[] { k, bx * hs, top * hs, dw * hs, h * hs });
			box(bx, top, dw, h, 44);
			String title = k == 0 ? T.day1 : k == 1 ? T.day2 : T.weekdayUp(w.dayDates.get(k), true);
			head(top, 44, cx, dw - 20, title, 0);
			String[] dd = T.describe(w.dayCodes.get(k), true);
			String hl = t(w.dayHi.get(k)) + "° / " + t(w.dayLo.get(k)) + "°";
			float p = fit(true, 38, dw - 16, hl), ic = Math.min(90, h - 44 - p - 96);
			float iy = top + 44 + Math.max(6, (h - 44 - ic - p - 86) / 2), ty = iy + ic + 4;
			dayIcon(dd[0], cx - ic / 2, iy, ic);
			ctext(true, p, ty, cx, hl, c.ink);
			ctext(false, fit(false, 25, dw - 14, dd[1]), ty + p + 6, cx, dd[1], c.ink);
			ctext(false, 22, ty + p + 40, cx, T.pop + " " + w.dayPop.get(k) + "%", c.dim);
		}
		fadeH(days, dl, top, dr - dl, h);
		g.unclip();
	}

	/**
	 * Tablet: the screen split in two. Landscape: the weather now in the left half, the boxes in
	 * the right one; portrait: the weather now on top (42%), the boxes under it. The weather now
	 * keeps room for three code warnings, shown or not; the boxes (next hours, five days, sun / UV /
	 * pollen) are drawn 20% larger.
	 */
	private void drawTablet(float ch) {
		boolean land = cw > ch;
		if (land) { doorL = cw / 2; doorR = cw - 16; } else { doorL = 0; doorR = cw; }
		float fb = ch - 76;
		btnCity[1] = fb;
		btnLocate[1] = fb;
		warnArea[2] = 0;
		alerts.area[2] = 0;
		for (Strip st : strips()) st.area[2] = 0;
		String label = headName(cw / 2 - 160);
		float lp = fit(true, 40, cw / 2 - 160, label);
		ltext(true, lp, 56 - lp * 0.5f, 124, label, c.ink);
		cityArea[0] = 124; cityArea[1] = 24; cityArea[2] = Math.max(200, g.width(true, lp, label)); cityArea[3] = 64;
		if (w == null) {
			String msg = error.length() > 0 ? error : T.loading;
			ctext(true, fit(true, 48, cw - 200, msg), ch / 3, cw / 2, msg, c.ink);
			footer(fb);
			return;
		}
		// Farmer mode, merged boxes (v2.81, as on the phone): portrait keeps one row of wide boxes
		// under the weather now, which gets the room of the second row.
		boolean merged = farmer && farmMerged && parcel != null; // v2.051: only on a parcel's page
		float bs = 1.2f, MH = 330, ih = 190;
		float nl = 40, nr = land ? cw / 2 - 20 : cw - 40, nt = land ? (pages > 1 && !tagLow ? 132 : 116) : 146, nb = land ? fb - 20 : ch * 0.42f;
		if (merged && !land) nb = Math.max(nb, fb - 14 - (MH + 14 + ih + 24) * bs);
		dots((nl + nr) / 2, 112, pages, page);
		float wf = 1.25f, wb = drawWarnBoxes(nl, nt, nr - nl, 3, wf);
		// v5.32 (Viorel): no room kept empty for warnings that are not there; the weather now in
		// two halves, centred top to bottom (as on the phone).
		float top = (wb > 0 ? wb : nt) + 16;
		float lineY = nb - 76;
		String[] d = T.describe(w.code, w.isDay);
		drawNowSplit(d[0], nl, top, nr, lineY - 16);
		icLeft = 0; icRight = W;
		setNow(nl, top, nr - nl, lineY + 80 - top);
		if (merged) nowTexts(d[1], lineY - 10, nl, nr);
		else {
		card(nl, lineY - 8, nr - nl, 96, 26);
		float sp = skySize(42, (nr - nl) / 2 - 36, d[1]);
		rtext(true, sp, lineY - 2, nr - 22, d[1], c.ink);
		windLine(30, lineY + 44, nr - 22);
		if (!Double.isNaN(w.feels)) ltext(true, sp, lineY - 2, nl + 22, feelsText(), c.ink);
		if (!Double.isNaN(w.tmax) && !Double.isNaN(w.tmin))
			ltext(false, 30, lineY + 44, nl + 22, T.hi + " " + t(w.tmax) + "° / " + T.lo + " " + t(w.tmin) + "°", c.dim);
		}

		// The boxes, in units 1.2 times larger.
		Gfx g0 = g;
		g = new Scaled(g0, bs);
		hs = bs;
		float bx = (land ? cw / 2 + 20 : 40) / bs, bw = (land ? cw / 2 - 60 : cw - 80) / bs, by = (land ? 146 : nb + 24) / bs;
		if (merged) {
			float avail = (fb - 14) / bs - by, mh = avail - ih - 14;
			peekW = land ? 15 : 30;
			if (land) drawMergedColumn(bx, by, bw, mh);
			else drawMergedRow(bx, by, bw, mh);
			peekW = 30;
			for (int k = 0; k < 4; k++) hours.area[k] *= bs;
			drawInfoStrip(bx, by + mh + 14, bw, ih);
			for (int k = 0; k < 4; k++) info.area[k] *= bs;
			g = g0;
			hs = 1;
			footer(fb);
			return;
		}
		boolean fp = farmer && parcel != null; // v2.052: a town's page as in normal mode
		float avail = (fb - 14) / bs - by, hh = fp ? Math.min(420, (avail - ih - 28) / 2) : Math.min(300, (avail - ih - 28) / 2), dh = avail - ih - 28 - hh;
		drawNextHours(bx, by, bw, hh, true);
		for (int k = 0; k < 4; k++) hours.area[k] *= bs;
		float dy = by + hh + 14, dw = (bw - 4 * 12) / 5;
		if (fp) {
			drawRainRow(bx, dy, bw, dh);
			for (int k = 0; k < 4; k++) rain.area[k] *= bs;
		}
		for (int k = 0; k < (fp ? 0 : 5); k++) {
			float x = bx + k * (dw + 12), cx = x + dw / 2;
			box(x, dy, dw, dh, 44);
			if (k >= w.dayDates.size()) continue;
			head(dy, 44, cx, dw - 16, k == 0 ? T.day1 : k == 1 ? T.day2 : T.weekdayUp(w.dayDates.get(k), true), 0);
			String[] dd = T.describe(w.dayCodes.get(k), true);
			String hl = t(w.dayHi.get(k)) + "° / " + t(w.dayLo.get(k)) + "°";
			float p = fit(true, 40, dw - 16, hl), ic = Math.max(40, Math.min(Math.min(120, dw - 24), dh - 44 - p - 84));
			float iy = dy + 44 + Math.max(6, (dh - 44 - ic - 6 - p - 62) / 2), ty = iy + ic + 6;
			dayIcon(dd[0], cx - ic / 2, iy, ic);
			ctext(true, p, ty, cx, hl, c.ink);
			ctext(false, fit(false, 23, dw - 12, dd[1]), ty + p + 6, cx, dd[1], c.ink);
			ctext(false, 21, ty + p + 36, cx, T.pop + " " + w.dayPop.get(k) + "%", c.dim);
		}
		drawInfoStrip(bx, dy + dh + 14, bw, ih);
		for (int k = 0; k < 4; k++) info.area[k] *= bs;
		g = g0;
		hs = 1;
		footer(fb);
	}

	/** Draws through G with every length multiplied by S. */
	private static final class Scaled implements Gfx {
		final Gfx g;
		final float s;

		Scaled(Gfx g, float s) {
			this.g = g;
			this.s = s;
		}

		public void rect(float x, float y, float w, float h, int c) {
			g.rect(x * s, y * s, w * s, h * s, c);
		}

		public void roundRect(float x, float y, float w, float h, float r, int c) {
			g.roundRect(x * s, y * s, w * s, h * s, r * s, c);
		}

		public void text(boolean b, float px, float top, float left, String t, int c) {
			g.text(b, px * s, top * s, left * s, t, c);
		}

		public float width(boolean b, float px, String t) {
			return g.width(b, px * s, t) / s;
		}

		public void icon(String a, float x, float y, float w, float h, int c) {
			g.icon(a, x * s, y * s, w * s, h * s, c);
		}

		public void image(String a, int sx, int sy, int sw, int sh, float x, float y, float w, float h, float al) {
			g.image(a, sx, sy, sw, sh, x * s, y * s, w * s, h * s, al);
		}

		public void sprite(String a, int sx, int sy, int sw, int sh, float x, float y, float w, float h, int c, float al, float rot, float px, float py) {
			g.sprite(a, sx, sy, sw, sh, x * s, y * s, w * s, h * s, c, al, rot, px * s, py * s);
		}

		public void arc(float cx, float cy, float r, float st, float sw, float k, int c) {
			g.arc(cx * s, cy * s, r * s, st, sw, k * s, c);
		}

		public void poly(float[] xy, int c) {
			float[] q = new float[xy.length];
			for (int k = 0; k < xy.length; k++) q[k] = xy[k] * s;
			g.poly(q, c);
		}

		public void clip(float x, float y, float w, float h) {
			g.clip(x * s, y * s, w * s, h * s);
		}

		public void frost(float[] xy, int tint, int edge) {
			float[] q = new float[xy.length];
			for (int k = 0; k < xy.length; k++) q[k] = xy[k] * s;
			g.frost(q, tint, edge);
		}

		public void unclip() {
			g.unclip();
		}

		public void layerBegin(float x, float y, float w, float h) {
			g.layerBegin(x * s, y * s, w * s, h * s);
		}

		public void layerFade(float x, float y, float w, float h, boolean horizontal, float len, boolean start, boolean end) {
			g.layerFade(x * s, y * s, w * s, h * s, horizontal, len * s, start, end);
		}
	}

	/**
	 * The next hours as a row moved by the finger: first the precipitation chart when rain or snow
	 * is due within 12 hours, then one box per hour (the next one peeks in at the right); a line
	 * under the row.
	 */
	private void drawNextHours(float x, float y, float wd, float h, boolean line) {
		hours.area[2] = 0;
		hoursAlong(false);
		int avail = w.tileHours.size() - 1;
		if (avail < 1) {
			drawPrecipBox(x, y, wd, h, 46);
			return;
		}
		boolean chart = !farmer && rainText().length() > 0;
		float gap = 16, peek = peekW, bh = line ? h - 26 : h;
		int per = Math.max(1, Math.min(avail, (int) ((wd - peek + gap) / (140 + gap))));
		float bw = avail <= per && !chart ? (wd - gap * (avail - 1)) / avail : (wd - peek - gap * per) / per;
		// v3.90 (Viorel): the 12 hours in three parts of 4; when only one or two of them have
		// rain or snow, only those parts show, each in a box of its own; with all three, the
		// whole chart as before.
		int[] segs = chart ? wetParts() : new int[0];
		boolean split = segs.length > 0 && segs.length < 3;
		float sw = Math.max(bw * 1.45f, 196);
		// The chart leaves room for the edge of the first hour box, so it is clear the row goes on.
		float cwd = split ? segs.length * sw + (segs.length - 1) * gap : chartFull ? wd : wd - peek - gap, x0 = chart ? cwd + gap : 0, step = bw + gap;
		float[] starts = new float[avail + (chart ? 1 : 0)];
		int n = 0;
		if (chart) starts[n++] = x0;
		for (int i = 1; i < avail; i++) starts[n++] = x0 + i * step;
		hours.set(java.util.Arrays.copyOf(starts, n), x0 + avail * step - gap - wd);
		hours.area[0] = x; hours.area[1] = y; hours.area[2] = wd; hours.area[3] = bh;
		float tp = 44, dp = 24;
		for (int k = 1; k <= avail; k++) {
			if (!Double.isNaN(w.tileTemp[k])) tp = fit(true, tp, bw - 16, t(w.tileTemp[k]) + "°");
			dp = fit(false, dp, bw - 12, T.describe(w.tileCode[k], w.tileDay[k])[1]);
		}
		float sc = hours.scroll;
		float dl = doorL(x), dr = doorR(x + wd); // the door: the edge of the box or of the screen the row goes through
		g.clip(dl, y - 2, dr - dl, bh + 4);
		g.layerBegin(dl, y - 2, dr - dl, bh + 4);
		if (split) {
			for (int j = 0; j < segs.length; j++) {
				float sx = x - sc + j * (sw + gap);
				if (sx + sw >= dl - 4 && sx <= dr + 4) drawRainPart(sx, y, sw, bh, segs[j]);
				partArea[j][0] = sx * hs; partArea[j][1] = y * hs; partArea[j][2] = sw * hs; partArea[j][3] = bh * hs;
				partIdx[j] = segs[j];
			}
			parts = segs.length;
			precipArea[0] = (x - sc) * hs; precipArea[1] = y * hs; precipArea[2] = cwd * hs; precipArea[3] = bh * hs;
		} else if (chart && sc < cwd + 4) drawPrecipBox(x - sc, y, cwd, bh, 46);
		for (int k = 1; k <= avail; k++) {
			float bx = x + x0 + (k - 1) * step - sc;
			if (bx + bw < dl - 4 || bx > dr + 4) continue;
			drawHourBox(k, bx, y, bw, bh, tp, dp);
		}
		fadeH(hours, dl, y, dr - dl, bh);
		g.unclip();
		// v5.00: no lines between the rows (cards on the page).
	}

	/**
	 * Proposal: the weather now in two halves, the icon centred in the upper one and the
	 * temperature centred in the lower one, at the size they have today (computed for OLDBOT).
	 */
	private void drawNowHalves(String icon, float l, float top, float r, float bot, float oldBot) {
		float[] cb = centre(icon);
		float y0 = cb[1], y1 = cb[3];
		uPct = 34;
		dPct = 27;
		float s = 400, px = 348, room = oldBot - top - 40, cx = (l + r) / 2;
		while (true) {
			tempSize(px, r - l - 40);
			float tot = s * (y1 - y0) / 200 + tp * 15 / 100 + tp * 64 / 100;
			if (tot <= room || s < 120) break;
			s = s * 94 / 100;
			px = px * 94 / 100;
		}
		float ih = s * (y1 - y0) / 200, mid = (top + bot) / 2;
		icLeft = l; icRight = r; icPct = 100; icTop = -100000;
		drawIconC(icon, cx, (top + mid) / 2, s, ih / 2 + 1, r - l);
		icTop = 0;
		// Viorel (2026-11-07): the temperature 10 % larger and nearer the icon, still in the lower half.
		tempSize(tp * 1.1f, r - l - 40);
		float dh = tp * 64 / 100, dTop = Math.max(mid + 24, (mid + bot) / 2 - dh / 2 - (bot - mid) * 0.18f);
		drawTempAt(cx - tW / 2, dTop + dh);
		uPct = 43;
		dPct = 43;
	}

	/**
	 * Proposal: the lines under the weather now a little larger, the wind ring larger; the left
	 * and the right texts each keep to their half, so they never run over each other.
	 */
	/** v3.00: "Feels like 4°", written like the sky's word (bold, not in capitals). */
	private String feelsText() {
		return T.feels + " " + t(w.feels) + "°";
	}

	/** The size of the sky's word and of "Feels like" (the same for both): at most MAX, each within ROOM. */
	private float skySize(float max, float room, String sky) {
		float s = fit(true, max, room, sky);
		if (!Double.isNaN(w.feels)) s = Math.min(s, fit(true, max, room, feelsText()));
		return s;
	}

	private void nowTexts(String sky, float fy, float l, float r) {
		float half = (r - l) / 2 - 12, sz = 34;
		String hl = Double.isNaN(w.tmax) || Double.isNaN(w.tmin) ? "" : upper(T.hi + " " + t(w.tmax) + "° / " + T.lo + " " + t(w.tmin) + "°");
		float lp = fit(false, sz, half, hl);
		// v3.00 (Viorel): "Feels like" written like the sky: bold, the same size, on its line.
		float sp = skySize(44, half, sky);
		if (!Double.isNaN(w.feels)) ltext(true, sp, fy - 10, l, feelsText(), c.ink);
		if (hl.length() > 0) ltext(false, lp, fy + 48, l, hl, c.ink);
		rtext(true, sp, fy - 10, r - 6, sky, c.ink);
		if (!Double.isNaN(w.wind)) {
			String speed = unitF ? Math.round(w.wind * 0.621371) + " mph" : Math.round(w.wind) + " km/h";
			String from = !Double.isNaN(w.windDir) ? Tr.dirs8()[(int) Math.round(((w.windDir % 360) + 360) % 360 / 45) % 8] + " " : "";
			float wp = fit(false, sz, half - sz * 1.7f - 12, upper(T.wind + " " + from + speed));
			windRing = 0.85f;
			windLine(wp, fy + 48, r - 6);
			windRing = 0.62f;
		}
	}

	/**
	 * Farmer mode, proposal: one box per hour, twice as wide, with the hour's weather (icon,
	 * temperature, sky) on the left and its rain (chance, bar, mm, kind) on the right.
	 */
	private void drawMergedRow(float x, float y, float wd, float h) {
		hours.area[2] = 0;
		rain.area[2] = 0;
		hoursAlong(false);
		mergedShown = true;
		int avail = w.tileHours.size() - 1;
		if (avail < 1) return;
		float gap = 16, peek = peekW;
		int per = Math.max(1, Math.min(avail, (int) ((wd - peek + gap) / (280 + gap))));
		float bw = (wd - peek - gap * per) / per, step = bw + gap;
		float[] starts = new float[avail];
		for (int i = 0; i < avail; i++) starts[i] = i * step;
		hours.set(starts, avail * step - gap - wd);
		hours.area[0] = x; hours.area[1] = y; hours.area[2] = wd; hours.area[3] = h;
		float dl = doorL(x), dr = doorR(x + wd); // the door: the edge of the box or of the screen the row goes through
		g.clip(dl, y - 2, dr - dl, h + 4);
		g.layerBegin(dl, y - 2, dr - dl, h + 4);
		for (int k = 1; k <= avail; k++) {
			float bx = x + (k - 1) * step - hours.scroll;
			if (bx + bw < dl - 4 || bx > dr + 4) continue;
			drawMergedBox(k, bx, y, bw, h);
		}
		fadeH(hours, dl, y, dr - dl, h);
		g.unclip();
	}

	/** Landscape, proposal: the same boxes as wide as the middle part, two one over the other, moved up and down. */
	private void drawMergedColumn(float x, float y, float wd, float h) {
		hours.area[2] = 0;
		rain.area[2] = 0;
		hoursAlong(true);
		mergedShown = true;
		int avail = w.tileHours.size() - 1;
		if (avail < 1) return;
		float gap = 14, peek = 26, bh = (h - peek - 2 * gap) / 2, step = bh + gap;
		float[] starts = new float[avail];
		for (int i = 0; i < avail; i++) starts[i] = i * step;
		hours.set(starts, avail * step - gap - h);
		hours.area[0] = x; hours.area[1] = y; hours.area[2] = wd; hours.area[3] = h;
		g.clip(x - 2, y, wd + 4, h);
		g.layerBegin(x - 2, y, wd + 4, h);
		for (int k = 1; k <= avail; k++) {
			float by = y + (k - 1) * step - hours.scroll;
			if (by + bh < y - 4 || by > y + h + 4) continue;
			drawMergedBox(k, x, by, wd, bh);
		}
		fadeV(hours, x, y, wd, h);
		g.unclip();
	}

	/** The hours move sideways, or up and down (landscape, merged boxes); turning starts again at the first hour. */
	private void hoursAlong(boolean vertical) {
		if (hours.vertical == vertical) return;
		hours.vertical = vertical;
		hours.scroll = 0;
	}

	/** One merged box: the hour on top; its weather in the left half, its rain in the right half. */
	private void drawMergedBox(int k, float bx, float y, float bw, float h) {
		float hd = 46, half = bw / 2, body = h - hd;
		hourHits.add(new float[] { k, bx * hs, y * hs, bw * hs, h * hs });
		box(bx, y, bw, h, hd);
		head(y, hd, bx + bw / 2, bw - 12, Texts.clock(w.tileHours.get(k), clk12), 0);
		g.rect(bx + half - 1, y + hd + 14, 2, body - 28, rule());
		String[] d = T.describe(w.tileCode[k], w.tileDay[k]);
		String tt = Double.isNaN(w.tileTemp[k]) ? "–" : t(w.tileTemp[k]) + "°";
		int p = probAt(k), kind = kindAt(k);
		String pc = p + "%";
		double a = mmAt(k);
		String amt = a >= 0.05 ? mm(a) : "0 " + (unitF ? "in" : "mm");
		// Viorel (2026-11-07): "Type: rain", or "no precipitation".
		String kw = kind == 0 ? Tr.t("no precipitation", "fără precipitații") : Tr.t("Type: ", "Tip: ") + kindWord(kind);
		// The sky and the kind of rain in larger letters near the bottom line, centred in their half.
		float lx = bx + half / 2, rx = bx + half + half / 2;
		// Viorel: as large as the box allows, in the light ink (not grey), each fitted to its half.
		float labMax = Math.min(42, body * 0.2f);
		float labL = fit(true, labMax, half - 20, d[1]), labR = fit(true, labMax, half - 20, kw), lab = Math.max(labL, labR);
		float labY = y + h - 14 - lab;
		ctext(true, labL, labY + (lab - labL) / 2, lx, d[1], c.ink);
		ctext(true, labR, labY + (lab - labR) / 2, rx, kw, c.ink);
		float room = labY - 10 - (y + hd);
		if (body >= 200) {
			// Tall: icon over temperature; chance over bar over mm.
			float tp = fit(true, 50, half - 16, tt);
			float ic = Math.min(Math.min(96, half * 0.66f), room - tp - 26);
			float top = y + hd + (room - (ic + 8 + tp)) / 2;
			drawIcon(Weather.iconOf(w.tileCode[k], w.tileDay[k]), lx - ic / 2, top, ic);
			ctext(true, tp, top + ic + 8, lx, tt, c.ink);
			float pp = fit(true, 50, half - 16, pc);
			float rt = y + hd + (room - (pp + 16 + 12 + 12 + 28)) / 2;
			ctext(true, pp, rt, rx, pc, p >= Weather.RAIN_PROBABILITY ? c.ink : c.dim);
			float by = rt + pp + 16, bl = bx + half + 14, bwid = half - 28;
			g.roundRect(bl, by, bwid, 12, 6, c.dry);
			if (p > 0) g.roundRect(bl, by, Math.max(12, bwid * p / 100), 12, 6, kind == 3 ? snowBar() : rainBar());
			ctext(false, fit(false, 28, half - 14, amt), by + 24, rx, amt, c.ink);
		} else {
			// Low and wide (landscape): icon beside temperature; chance beside bar and mm.
			float ic = Math.min(room - 16, half * 0.34f), ix = bx + 22, iy = y + hd + (room - ic) / 2;
			drawIcon(Weather.iconOf(w.tileCode[k], w.tileDay[k]), ix, iy, ic);
			float tx = ix + ic + 12, tw = bx + half - 14 - tx, tc = tx + tw / 2;
			float tp = fit(true, 52, tw, tt);
			ctext(true, tp, y + hd + (room - tp) / 2, tc, tt, c.ink);
			float rl = bx + half + 18, rw = half - 36, pw = rw * 0.44f;
			float pp = fit(true, 50, pw, pc);
			ctext(true, pp, y + hd + (room - pp) / 2, rl + pw / 2, pc, p >= Weather.RAIN_PROBABILITY ? c.ink : c.dim);
			float ml = rl + pw + 12, mw = rw - pw - 12, mc = ml + mw / 2;
			float mt = y + hd + (room - (12 + 10 + 28)) / 2;
			g.roundRect(ml, mt, mw, 12, 6, c.dry);
			if (p > 0) g.roundRect(ml, mt, Math.max(12, mw * p / 100), 12, 6, kind == 3 ? snowBar() : rainBar());
			ctext(false, fit(false, 28, mw, amt), mt + 22, mc, amt, c.ink);
		}
	}

	/** One hour: the hour on top, the icon, the temperature and the sky. */
	private void drawHourBox(int k, float x, float y, float bw, float bh, float tp, float dp) {
		float hd = 44, cx = x + bw / 2;
		hourHits.add(new float[] { k, x * hs, y * hs, bw * hs, bh * hs });
		box(x, y, bw, bh, hd);
		head(y, hd, cx, bw - 12, Texts.clock(w.tileHours.get(k), clk12), 0);
		String[] d = T.describe(w.tileCode[k], w.tileDay[k]);
		float room = bh - hd - tp - dp - 34, ic = Math.min(Math.min(96, bw * 0.6f), room);
		float top = y + hd + (bh - hd - (ic + 4 + tp + 6 + dp)) / 2;
		drawIcon(Weather.iconOf(w.tileCode[k], w.tileDay[k]), cx - ic / 2, top, ic);
		float ty = top + ic + 4;
		if (!Double.isNaN(w.tileTemp[k])) ctext(true, tp, ty, cx, t(w.tileTemp[k]) + "°", c.ink);
		ctext(false, dp, ty + tp + 6, cx, d[1], c.dim);
	}

	/** N dots centred on CX, the current one in ink (nothing for a single page). */
	/** Room taken at the left under the top line by "FARMER MODE" (the "updated" text keeps clear of it). */
	private float farmTagW;

	/**
	 * Farmer mode (v2.63, Viorel): "FARMER MODE" under the top line, left under the ⚙︎ button, at the
	 * height of the dots and of "updated"; it keeps clear of the dots centred at CX.
	 */
	private boolean tagLow, statsLow;

	private void farmTag(float cx, int n) {
		farmTagW = 0;
		if (!farmer || tagLow) return;
		String s = Tr.t("FARMER MODE", "MODUL FERMIER");
		float maxw = n > 1 ? cx - (n * 22 - 10) / 2f - 24 - 40 : 380;
		float p = fit(true, 25, Math.max(60, maxw), s);
		ltext(true, p, 110 + (25 - p) / 2, 40, s, c.accent);
		farmTagW = g.width(true, p, s) + 30;
	}

	/**
	 * v3.10 (Viorel): on a parcel's main screen a "Statistics · PDF" button; phone portrait under
	 * "FARMER MODE", otherwise in the status row right of the buttons. Not on the town's screen.
	 */
	public final float[] btnStats = { 0, 0, 0, 0 };

	private float statsButton(float x, float y, float h, float maxW, float px) {
		btnStats[2] = 0;
		if (parcel == null || !farmer) return x;
		String s = Tr.t("Statistics · PDF", "Statistică · PDF");
		float p = fit(true, px, Math.max(60, maxW - 36), s), bw = g.width(true, p, s) + 36;
		btnStats[0] = x; btnStats[1] = y; btnStats[2] = bw; btnStats[3] = h;
		button(btnStats);
		ltext(true, p, y + h / 2 - p * 0.56f, x + 18, s, c.ink);
		return x + bw;
	}

	/** Landscape (v3.10, Viorel): the dots go down into the status row, centred. */
	private int lowPages, lowPage;

	private void dots(float cx, float y, int n, int cur) {
		farmTag(cx, n);
		lowPages = 0;
		if (tagLow) { lowPages = n; lowPage = cur; return; }
		if (n <= 1) return;
		float dx = cx - (n * 22 - 10) / 2f;
		for (int k = 0; k < n; k++) g.roundRect(dx + k * 22, y, 12, 12, 6, k == cur ? c.ink : c.dim);
	}

	// --- Farmer mode (v2.50) -----------------------------------------------------------

	/** The index in FARM of tile hour K (-1 when FARM lacks it). */
	public int farmIndex(int k) {
		if (farm == null || w == null || w.tileHours.isEmpty() || k < 0 || k >= w.tileHours.size()) return -1;
		int cur = farm.nowIndex(now), start = Math.max(0, cur < 0 ? 0 : cur - 3);
		String first = w.tileHours.get(0);
		for (int i = start; i < farm.size() && i < start + 30; i++) {
			if (farm.hourOf(i).equals(first)) return farm.has(i + k) ? i + k : -1;
		}
		return -1;
	}

	/** The chance (%) of rain in tile hour K: from the farmer's forecast, else the usual one. */
	private int probAt(int k) {
		int i = farmIndex(k);
		if (i >= 0 && !Double.isNaN(farm.prob[i])) return (int) Math.round(farm.prob[i]);
		return k < w.tileProb.length ? w.tileProb[k] : 0;
	}

	private double mmAt(int k) {
		int i = farmIndex(k);
		if (i >= 0 && !Double.isNaN(farm.precip[i])) return farm.precip[i];
		return k < w.tileAmt.length ? w.tileAmt[k] : 0;
	}

	/** 0 dry, 1 rain, 2 showers, 3 snow, 4 sleet (rain and snow) of tile hour K. */
	private int kindAt(int k) {
		int i = farmIndex(k);
		double mm = mmAt(k);
		if (i >= 0) {
			double sn = nz(farm.snow[i]), ra = nz(farm.rain[i]), sh = nz(farm.showers[i]);
			if (sn > 0 && ra + sh > 0) return 4;
			if (sn > 0) return 3;
			if (sh > ra && sh > 0) return 2;
			if (ra > 0 || mm > 0) return 1;
		} else if (mm > 0) return Weather.snowCode(w.tileCode[k]) ? 3 : 1;
		int p = probAt(k);
		if (p >= 30) return k < w.tileCode.length && Weather.snowCode(w.tileCode[k]) ? 3 : 1;
		return 0;
	}

	private String kindWord(int kind) {
		switch (kind) {
		case 1: return Tr.t("rain", "ploaie");
		case 2: return Tr.t("showers", "averse");
		case 3: return Tr.t("snow", "ninsoare");
		case 4: return Tr.t("sleet", "lapoviță");
		default: return Tr.t("dry", "uscat");
		}
	}

	private static double nz(double v) {
		return Double.isNaN(v) ? 0 : v;
	}

	/** A number with one decimal, the language's decimal point. */
	private static String d1(double v) {
		return String.format(java.util.Locale.US, "%.1f", v).replace('.', Tr.dot());
	}

	/** Millimetres (or inches when imperial). */
	private String mm(double v) {
		return unitF ? String.format(java.util.Locale.US, "%.2f", v / 25.4).replace('.', Tr.dot()) + " in" : d1(v) + " mm";
	}

	private String kmh(double v) {
		return unitF ? Math.round(v * 0.621371) + " mph" : Math.round(v) + " km/h";
	}

	private String deg(double v) {
		return Double.isNaN(v) ? "–" : t(v) + "°";
	}

	private static String dir8(double deg) {
		return Double.isNaN(deg) ? "–" : Tr.dirs8()[Farm.sector(deg)];
	}

	/**
	 * Farmer mode: the hours as rain-chance boxes, moved sideways like the hour boxes (each: the
	 * hour, the chance in big digits, a bar as full as the chance, the amount and the kind).
	 */
	private void drawRainRow(float x, float y, float wd, float h) {
		rain.area[2] = 0;
		int avail = w.tileHours.size() - 1;
		if (avail < 1) return;
		float gap = 16, peek = peekW;
		int per = Math.max(1, Math.min(avail, (int) ((wd - peek + gap) / (140 + gap))));
		float bw = (wd - peek - gap * per) / per, step = bw + gap;
		float[] starts = new float[avail];
		for (int i = 0; i < avail; i++) starts[i] = i * step;
		rain.set(starts, avail * step - gap - wd);
		rain.area[0] = x; rain.area[1] = y; rain.area[2] = wd; rain.area[3] = h;
		float hd = 44, pp = Math.min(54, (h - hd) * 0.34f);
		float dl = doorL(x), dr = doorR(x + wd); // the door: the edge of the box or of the screen the row goes through
		g.clip(dl, y - 2, dr - dl, h + 4);
		g.layerBegin(dl, y - 2, dr - dl, h + 4);
		for (int k = 1; k <= avail; k++) {
			float bx = x + (k - 1) * step - rain.scroll, cx = bx + bw / 2;
			if (bx + bw < dl - 4 || bx > dr + 4) continue;
			rainHits.add(new float[] { k, bx * hs, y * hs, bw * hs, h * hs });
			box(bx, y, bw, h, hd);
			head(y, hd, cx, bw - 12, Texts.clock(w.tileHours.get(k), clk12), 0);
			int p = probAt(k), kind = kindAt(k);
			float body = h - hd, top = y + hd + Math.max(6, (body - pp - 22 - 26 - 24) / 2 - 4);
			String pc = p + "%";
			ctext(true, fit(true, pp, bw - 16, pc), top, cx, pc, p >= Weather.RAIN_PROBABILITY ? c.ink : c.dim);
			float by = top + pp + 8, bl = bx + 14, bwid = bw - 28;
			g.roundRect(bl, by, bwid, 12, 6, c.dry);
			if (p > 0) g.roundRect(bl, by, Math.max(12, bwid * p / 100), 12, 6, kind == 3 ? snowBar() : rainBar());
			double a = mmAt(k);
			String amt = a >= 0.05 ? mm(a) : "0 " + (unitF ? "in" : "mm");
			ctext(false, fit(false, 24, bw - 12, amt), by + 22, cx, amt, c.ink);
			String kw = kindWord(kind);
			ctext(false, fit(false, 22, bw - 12, kw), by + 52, cx, kw, c.dim);
		}
		fadeH(rain, dl, y, dr - dl, h);
		g.unclip();
	}

	/** Farmer mode: the box under X, Y: { 0 hour box / 1 rain box, hour index }; null for none. */
	public int[] farmBoxAt(float x, float y) {
		if (!farmer || w == null) return null;
		for (float[] b : infoHits)
			if (b.length > 5 && farmInfo(infoId((int) b[0])) && x >= b[1] && x <= b[1] + b[3] && y >= b[2] && y <= b[2] + b[4]) return new int[] { 2, (int) b[0] };
		for (Strip st : new Strip[] { info, grid }) {
			if (st.area[2] <= 0 || x < st.area[0] || x > st.area[0] + st.area[2] || y < st.area[1] || y > st.area[1] + st.area[3]) continue;
			for (float[] b : infoHits)
				if (farmInfo(infoId((int) b[0])) && x >= b[1] && x <= b[1] + b[3] && y >= b[2] && y <= b[2] + b[4]) return new int[] { 2, (int) b[0] };
		}
		for (int kind = 0; kind < 2; kind++) {
			Strip st = kind == 0 ? hours : rain;
			if (st.area[2] <= 0 || x < st.area[0] || x > st.area[0] + st.area[2] || y < st.area[1] || y > st.area[1] + st.area[3]) continue;
			for (float[] b : kind == 0 ? hourHits : rainHits)
				if (x >= b[1] && x <= b[1] + b[3] && y >= b[2] && y <= b[2] + b[4]) return new int[] { kind, (int) b[0] };
		}
		return null;
	}

	/** Where box KIND / K is (x, y, w, h), for the bubble's arrow. */
	public float[] farmBoxRect(int kind, int k) {
		if (kind == 2) {
			for (float[] b : infoHits) if ((int) b[0] == k) return new float[] { b[1], b[2], b[3], b[4] };
			return new float[] { cw / 2 - 50, 900, 100, 100 };
		}
		for (float[] b : kind == 0 ? hourHits : rainHits) if ((int) b[0] == k) return new float[] { b[1], b[2], b[3], b[4] };
		return new float[] { cw / 2 - 50, 400, 100, 100 };
	}

	/** The notice when the farmer's data did not come (Viorel: say they come and are notified later). */
	public static String farmMissing() {
		return Tr.t("The farmer's data (hourly wind, humidity, soil) come only from Open-Meteo, which is not answering now. When access is back, the app downloads them by itself.",
				"Datele pentru fermieri (vânt orar, umiditate, sol) vin doar de la Open-Meteo, care nu răspunde acum. Când accesul revine, aplicația le descarcă singură.");
	}

	/** The Open-Meteo source line (v3.20: in a bubble or on a page only once, at the bottom). */
	public static String srcOM() {
		return Tr.t("Source: Open-Meteo (open-meteo.com), weather models.", "Sursa: Open-Meteo (open-meteo.com), modele meteo.");
	}

	/** The soil values are estimates (v3.20: without the source, which comes at the bottom). */
	public static String soilEst() {
		return Tr.t("Soil moisture and soil temperature are estimates of the weather model, not measurements.",
				"Umiditatea și temperatura solului sunt estimări ale modelului meteo, nu măsurători.");
	}

	private static String join(String[] a) {
		StringBuilder b = new StringBuilder();
		for (int k = 0; k < a.length; k++) b.append(k > 0 ? "\t" : "").append(a[k]);
		return b.toString();
	}

	/** A table for a bubble (v3.20): { "T", header, rows… }, the cells separated by tabs. */
	static String[] table(String[] head, List<String[]> rows) {
		String[] out = new String[rows.size() + 2];
		out[0] = "T";
		out[1] = join(head);
		for (int k = 0; k < rows.size(); k++) out[k + 2] = join(rows.get(k));
		return out;
	}

	/** "Estimated data" note for the soil values (Viorel: say they are estimated and from where). */
	public static String soilNote() {
		return Tr.t("Soil moisture and soil temperature are estimates of the weather model, not measurements · source: Open-Meteo (open-meteo.com).",
				"Umiditatea și temperatura solului sunt estimări ale modelului meteo, nu măsurători · sursa: Open-Meteo (open-meteo.com).");
	}

	/** Soil moisture as percent of volume and in words. */
	public String soilText(double m) {
		if (Double.isNaN(m)) return "–";
		int lv = Farm.soilLevel(m);
		String[] words = { Tr.t("dry", "uscat"), Tr.t("moderate", "potrivit"), Tr.t("moist", "umed"), Tr.t("very wet", "foarte umed") };
		return Math.round(m * 100) + "% · " + words[lv];
	}

	/** The title of hour K: "15:00 · Sâm 7". */
	private String hourTitle(int k) {
		String hr = Texts.clock(w.tileHours.get(k), clk12);
		int i = farmIndex(k);
		String date = i >= 0 ? farm.dateOf(i) : "";
		return date.length() == 10 ? hr + " · " + T.weekdayUp(date, true) : hr;
	}

	/**
	 * Farmer mode, the hour box K: the details for the bubble, first { "title", … }, then
	 * { "h" header | "t" text, … }.
	 */
	public List<String[]> hourInfo(int k) {
		List<String[]> out = new java.util.ArrayList<String[]>();
		if (w == null || k < 0 || k >= w.tileHours.size()) return out;
		out.add(new String[] { "title", hourTitle(k) });
		String[] d = T.describe(w.tileCode[k], w.tileDay[k]);
		out.add(new String[] { "V", deg(w.tileTemp[k]) + " · " + d[1] });
		int i = farmIndex(k);
		if (i < 0) {
			out.add(new String[] { "v", Tr.t("Rain chance: ", "Prob. ploaie: ") + probAt(k) + "% · " + mm(mmAt(k)) });
			out.add(new String[] { "t", farmMissing() });
			return out;
		}
		int di = farm.dayIndex(farm.dateOf(i));
		if (di >= 0) out.add(new String[] { "v", Tr.t("Day min. / max.: ", "Min. / max. zi: ") + deg(farm.dMin[di]) + " / " + deg(farm.dMax[di]) });
		out.add(new String[] { "h", Tr.t("Wind", "Vânt") });
		if (!Double.isNaN(farm.wind[i]))
			out.add(new String[] { "v", Tr.t("Speed: ", "Viteza: ") + kmh(farm.wind[i]) + (Double.isNaN(farm.gust[i]) ? "" : " · " + Tr.t("gusts ", "rafale ") + kmh(farm.gust[i])) });
		out.add(new String[] { "v", Tr.t("Direction: from ", "Direcția: dinspre ") + dir8(farm.dir[i]) + (Double.isNaN(farm.dir[i]) ? "" : " (" + Math.round(farm.dir[i]) + "°)") });
		int sh = Farm.windShift(farm, i, 12);
		if (sh >= 0)
			out.add(new String[] { "t", Tr.t("Change: it turns from ", "Schimbare: se întoarce dinspre ") + dir8(farm.dir[i]) + Tr.t(" to ", " spre ") + dir8(farm.dir[sh])
					+ Tr.t(" around ", " în jurul orei ") + Texts.clock(farm.hourOf(sh), clk12) });
		else if (!Double.isNaN(farm.dir[i]))
			out.add(new String[] { "t", Tr.t("Change: it keeps its direction for the next 12 hours", "Schimbare: își păstrează direcția în următoarele 12 ore") });
		out.add(new String[] { "h", Tr.t("Air and rain", "Aer și ploaie") });
		if (!Double.isNaN(farm.hum[i])) out.add(new String[] { "v", Tr.t("Air hum.: ", "Umid. aer: ") + Math.round(farm.hum[i]) + "%" });
		out.add(new String[] { "v", Tr.t("Rain chance: ", "Prob. ploaie: ") + probAt(k) + "% · " + mm(mmAt(k)) });
		out.add(new String[] { "h", Tr.t("Soil (estimated)", "Sol (estimat)") });
		out.add(new String[] { "v", Tr.t("Soil moist. 3–9 cm: ", "Umid. sol 3–9 cm: ") + soilText(farm.soilM[i]) });
		out.add(new String[] { "v", Tr.t("Soil temp. (surf.): ", "Temp. sol (supraf.): ") + deg(farm.soilT[i]) });
		out.add(new String[] { "s", soilEst() });
		out.add(new String[] { "s", srcOM() });
		return out;
	}

	/** Farmer mode, a merged box K (v2.70): the hour's details, then its rain, in one bubble. */
	public List<String[]> hourRainInfo(int k) {
		List<String[]> out = hourInfo(k);
		if (out.isEmpty() || farmIndex(k) < 0) return out;
		List<String[]> r = rainInfo(k);
		out.add(new String[] { "h", Tr.t("Rain", "Ploaie") });
		for (int j = 1; j < r.size(); j++) if (!r.get(j)[0].equals("V")) out.add(r.get(j));
		return out;
	}

	/** Farmer mode, the rain box K: the details for the bubble (as hourInfo). */
	public List<String[]> rainInfo(int k) {
		List<String[]> out = new java.util.ArrayList<String[]>();
		if (w == null || k < 0 || k >= w.tileHours.size()) return out;
		out.add(new String[] { "title", Tr.t("Rain · ", "Ploaie · ") + hourTitle(k) });
		int p = probAt(k), kind = kindAt(k), i = farmIndex(k);
		String chance = p >= 60 ? Tr.t("likely", "probabilă") : p >= 30 ? Tr.t("possible", "posibilă") : Tr.t("unlikely", "puțin probabilă");
		out.add(new String[] { "V", p + "% · " + mm(mmAt(k)) });
		out.add(new String[] { "v", Tr.t("Rain chance: ", "Prob. ploaie: ") + p + "% · " + chance });
		out.add(new String[] { "v", Tr.t("Amount: ", "Cantitate: ") + mm(mmAt(k)) });
		out.add(new String[] { "v", Tr.t("Kind: ", "Tip: ") + kindWord(kind) });
		if (i < 0) {
			out.add(new String[] { "t", farmMissing() });
			return out;
		}
		if (nz(farm.rain[i]) + nz(farm.showers[i]) + nz(farm.snow[i]) > 0) {
			StringBuilder b = new StringBuilder();
			if (nz(farm.rain[i]) > 0) b.append(Tr.t("rain ", "ploaie ")).append(mm(farm.rain[i]));
			if (nz(farm.showers[i]) > 0) b.append(b.length() > 0 ? " · " : "").append(Tr.t("showers ", "averse ")).append(mm(farm.showers[i]));
			if (nz(farm.snow[i]) > 0) b.append(b.length() > 0 ? " · " : "").append(Tr.t("snow ", "ninsoare ")).append(unitF ? d1(farm.snow[i] / 2.54) + " in" : d1(farm.snow[i]) + " cm");
			out.add(new String[] { "v", Tr.t("Of which: ", "Din care: ") + b });
		}
		if (!Double.isNaN(farm.cloud[i])) out.add(new String[] { "v", Tr.t("Cloud cover: ", "Nebulozitate: ") + Math.round(farm.cloud[i]) + "%" });
		if (!Double.isNaN(farm.hum[i])) out.add(new String[] { "v", Tr.t("Air hum.: ", "Umid. aer: ") + Math.round(farm.hum[i]) + "%" });
		// The rest of the day: how much rain and when it stops.
		String date = farm.dateOf(i);
		double tot = 0;
		for (int j = i; j < farm.size() && farm.dateOf(j).equals(date); j++) tot += nz(farm.precip[j]);
		out.add(new String[] { "v", Tr.t("Until 24:00: ", "Până la 24:00: ") + mm(tot) });
		out.add(new String[] { "t", Tr.t("The chance is how likely rain is in that hour, not how long it rains.", "Probabilitatea arată cât de probabil plouă în acea oră, nu cât timp plouă.") });
		out.add(new String[] { "s", srcOM() });
		return out;
	}

	// --- Parcels as main screens (v2.60) ----------------------------------------------

	// --- v3.10: the farmer's new boxes next to Sun (Viorel 2026-11-08) -------------------

	/** The US data of the place shown (NWS grid, drought, storm reports); null outside the US. */
	public UsFarm.Data us;

	/** The new farmer boxes: "f…" everywhere (Open-Meteo), "u…" only in the US. */
	static boolean xbox(String id) {
		return id.length() > 1 && (id.charAt(0) == 'f' || id.charAt(0) == 'u') && Character.isUpperCase(id.charAt(1));
	}

	static final String[] FARM_BOXES = { "fSpray", "fWater", "fStorm", "fGdd", "fTrend" };
	static final String[] US_BOXES = { "uNws", "uDrought", "uFire", "uHail" };

	private String xTitle(String id) {
		if (id.equals("fSpray")) return Tr.t("SPRAYING", "STROPIT");
		if (id.equals("fWater")) return Tr.t("WATER BALANCE", "BILANȚ APĂ");
		if (id.equals("fStorm")) return Tr.t("STORMS", "FURTUNI");
		if (id.equals("fGdd")) return Tr.t("GROWING DEGREES", "GRADE-ZILE");
		if (id.equals("fTrend")) return Tr.t("16 DAYS", "16 ZILE");
		if (id.equals("uNws")) return "NWS";
		if (id.equals("uDrought")) return Tr.t("DROUGHT", "SECETĂ");
		if (id.equals("uFire")) return Tr.t("FIRE", "INCENDIU");
		return Tr.t("HAIL", "GRINDINĂ");
	}

	private String xLong(String id) {
		if (id.equals("fSpray")) return Tr.t("Spraying window", "Fereastra de stropit");
		if (id.equals("fWater")) return Tr.t("Water balance", "Bilanțul apei");
		if (id.equals("fStorm")) return Tr.t("Storm risk", "Riscul de furtună");
		if (id.equals("fGdd")) return Tr.t("Growing degree days", "Grade-zile de creștere");
		if (id.equals("fTrend")) return Tr.t("Trend for 16 days", "Tendința pe 16 zile");
		if (id.equals("uNws")) return Tr.t("Official forecast (NWS)", "Prognoza oficială (NWS)");
		if (id.equals("uDrought")) return Tr.t("Drought (US Drought Monitor)", "Seceta (US Drought Monitor)");
		if (id.equals("uFire")) return Tr.t("Fire danger and lightning", "Pericol de incendiu și fulgere");
		return Tr.t("Hail and wind reports", "Rapoarte de grindină și vânt");
	}

	/** v2.010: Farm.spray, and with a crop also 6 too cold, 7 drop drying (ΔT) too low, 8 too high. */
	private int spray(int j) {
		int s = Farm.spray(farm, j);
		if (s == 0 && crop != null) {
			int b = Agro.block(farm, j);
			if (b == 3) return 6;
			if (b == 5) return 7;
			if (b == 6) return 8;
		}
		return s;
	}

	/** Farm.sprayWindow with the verdict above. */
	private int[] sprayWindow(int i, int n) {
		int a = -1, b = -1;
		for (int j = Math.max(0, i); j < Math.min(farm.size(), i + n); j++) {
			int s = spray(j);
			if (a < 0 && s == 0) a = j;
			else if (a >= 0 && s != 0) {
				b = j;
				break;
			}
		}
		return new int[] { a, b };
	}

	private String sprayWhy(int s) {
		if (s == 0) return Tr.t("good", "bun");
		if (s == 1) return Tr.t("too little wind", "vânt prea slab");
		if (s == 2) return Tr.t("too much wind", "vânt prea tare");
		if (s == 3) return Tr.t("rain", "ploaie");
		if (s == 4) return Tr.t("too hot", "prea cald");
		if (s == 5) return Tr.t("dry air", "aer uscat");
		if (s == 6) return Tr.t("too cold", "prea frig");
		if (s == 7) return Tr.t("drops dry too slowly (ΔT)", "picături uscate greu (ΔT)");
		if (s == 8) return Tr.t("drops dry too fast (ΔT)", "picături uscate prea repede (ΔT)");
		return "–";
	}

	private String stormWord(int l) {
		if (l == 0) return Tr.t("low", "scăzut");
		if (l == 1) return Tr.t("moderate", "moderat");
		if (l == 2) return Tr.t("high", "ridicat");
		if (l == 3) return Tr.t("very high", "foarte ridicat");
		return "–";
	}

	/** A temperature difference in °C or °F, with its sign. */
	private String dDeg(double d) {
		long v = Math.round(unitF ? d * 9 / 5 : d);
		return (v > 0 ? "+" : v < 0 ? "−" : "") + Math.abs(v) + "°";
	}

	/** Millimetres with a sign. */
	private String sMm(double v) {
		return (v > 0.05 ? "+" : v < -0.05 ? "−" : "") + mm(Math.abs(v));
	}

	private String gddText(double v) {
		return Double.isNaN(v) ? "–" : Long.toString(Math.round(unitF ? v * 1.8 : v));
	}

	/** The fire danger class word of the NWS grassland index (1–5), or the number. */
	private String fireWord(double v) {
		if (Double.isNaN(v)) return "–";
		int k = (int) Math.round(v);
		if (k == 1) return Tr.t("low", "scăzut");
		if (k == 2) return Tr.t("moderate", "moderat");
		if (k == 3) return Tr.t("high", "ridicat");
		if (k == 4) return Tr.t("very high", "foarte ridicat");
		if (k >= 5) return Tr.t("extreme", "extrem");
		return Long.toString(Math.round(v));
	}

	/** { value, line under it, second line } of new box ID. */
	private String[] xValues(String id) {
		String[] none = { "–", Tr.t("no data", "fără date"), "" };
		long ms = now.getTimeInMillis();
		if (id.startsWith("u")) {
			if (us == null) return none;
			if (id.equals("uNws")) {
				if (!us.hasGrid()) return new String[] { "–", Tr.t("NWS not answering", "NWS nu răspunde"), "" };
				double hi = us.max("maxTemperature", ms, ms + 24 * 3600000L), lo = us.max("minTemperature", ms, ms + 24 * 3600000L);
				double pop = us.max("probabilityOfPrecipitation", ms, ms + 12 * 3600000L);
				return new String[] { deg(hi) + " / " + deg(lo), Tr.t("rain ", "ploaie ") + (Double.isNaN(pop) ? "–" : Math.round(pop) + "%") + Tr.t(" in 12 h", " în 12 h"), "" };
			}
			if (id.equals("uDrought")) {
				if (us.drought == -2) return none;
				String[] w = { Tr.t("abnormally dry", "anormal de uscat"), Tr.t("moderate", "moderată"), Tr.t("severe", "severă"), Tr.t("extreme", "extremă"),
						Tr.t("exceptional", "excepțională") };
				if (us.drought < 0) return new String[] { Tr.t("none", "fără"), Tr.t("no drought", "fără secetă"), "" };
				return new String[] { "D" + us.drought, w[Math.min(4, us.drought)], "" };
			}
			if (id.equals("uFire")) {
				if (!us.hasGrid()) return new String[] { "–", Tr.t("NWS not answering", "NWS nu răspunde"), "" };
				double f = us.max("grasslandFireDangerIndex", ms, ms + 12 * 3600000L), th = us.max("probabilityOfThunder", ms, ms + 24 * 3600000L);
				return new String[] { fireWord(f), Tr.t("thunder ", "oraje ") + (Double.isNaN(th) ? "–" : Math.round(th) + "%"), "" };
			}
			if (!us.reportsOk) return none;
			int n = us.hail.size() + us.wind.size();
			String big = "";
			double mx = Double.NaN;
			for (Tornadoes.Report r : us.hail) {
				double in = UsFarm.hailInches(r.scale);
				if (!Double.isNaN(in) && (Double.isNaN(mx) || in > mx)) mx = in;
			}
			if (!Double.isNaN(mx)) big = Tr.t("hail up to ", "grindină până la ") + (unitF ? String.format(java.util.Locale.US, "%.2f in", mx) : Math.round(mx * 25.4) + " mm");
			return new String[] { Integer.toString(n), n == 0 ? Tr.t("none in 24–48 h", "niciunul în 24–48 h") : big.length() > 0 ? big : Tr.t("wind reports", "rapoarte de vânt"),
					unitF ? "≤ 31 mi" : "≤ 50 km" };
		}
		int i = farm == null ? -1 : farm.nowIndex(now);
		if (i < 0) return none;
		String today = Farm.date(now, 0);
		if (id.equals("fSpray")) {
			int s = spray(i);
			if (s == 0) {
				int[] wdw = sprayWindow(i, 24);
				return new String[] { Tr.t("YES", "DA"), wdw[1] > 0 ? Tr.t("until ", "până la ") + Texts.clock(farm.hourOf(wdw[1]), clk12) : Tr.t("next 24 h", "următoarele 24 h"), "" };
			}
			int[] wdw = sprayWindow(i + 1, 24);
			return new String[] { Tr.t("NO", "NU"), sprayWhy(s), wdw[0] > 0 ? Tr.t("good from ", "bun de la ") + Texts.clock(farm.hourOf(wdw[0]), clk12) : Tr.t("not in 24 h", "nu în 24 h") };
		}
		if (id.equals("fWater")) {
			double[] b = Farm.waterBalance(farm, today, 7);
			if (Double.isNaN(b[2])) return none;
			return new String[] { sMm(b[2]), Tr.t("7 days: rain − evaporation", "7 zile: ploaie − evaporare"), "" };
		}
		if (id.equals("fStorm")) {
			double[] st = Farm.storm(farm, i, 24);
			int l = Farm.stormLevel(st[0]);
			if (l < 0) return none;
			return new String[] { stormWord(l), "CAPE " + Math.round(st[0]) + " J/kg", st[1] >= 0 ? Tr.t("highest at ", "maxim la ") + Texts.clock(farm.hourOf((int) st[1]), clk12) : "" };
		}
		if (id.equals("fGdd")) {
			double[] g = Farm.gddSum(farm, today, Farm.KEEP_DAYS);
			if (Double.isNaN(g[0])) return none;
			return new String[] { gddText(g[0]), Tr.t("last ", "ultimele ") + Math.round(g[1]) + Tr.t(" days", " zile"), Tr.t("base ", "bază ") + (unitF ? "50°F" : "10°C") };
		}
		double[] tr = Farm.trend(farm, today);
		if (Double.isNaN(tr[1]) || Double.isNaN(tr[0])) return none;
		double dlt = tr[1] - tr[0];
		String word = dlt > 1.5 ? Tr.t("warmer", "mai cald") : dlt < -1.5 ? Tr.t("colder", "mai rece") : Tr.t("similar", "similar");
		return new String[] { word, dDeg(dlt) + Tr.t(" after day 7", " după ziua 7"), Tr.t("rain ", "ploaie ") + mm(tr[3]) };
	}

	/** New box ID: its details for the bubble. */
	private List<String[]> xInfo(String id) {
		List<String[]> out = new java.util.ArrayList<String[]>();
		out.add(new String[] { "title", xLong(id) + " · " + place() });
		String[] v = xValues(id);
		out.add(new String[] { "V", v[0] });
		if (v[1].length() > 0 || v[2].length() > 0) out.add(new String[] { "v", v[1] + (v[1].length() > 0 && v[2].length() > 0 ? " · " : "") + v[2] });
		long ms = now.getTimeInMillis();
		if (id.startsWith("u")) {
			if (us == null) return out;
			if (id.equals("uNws") && us.hasGrid()) {
				out.add(new String[] { "h", Tr.t("Next 24 hours, every 3 hours", "Următoarele 24 de ore, din 3 în 3") });
				List<String[]> tb = new java.util.ArrayList<String[]>();
				for (int k = 0; k < 8; k++) {
					long t = ms + k * 3 * 3600000L;
					Calendar c = (Calendar) now.clone();
					c.setTimeInMillis(t);
					String h = String.format(java.util.Locale.US, "%02d:00", c.get(Calendar.HOUR_OF_DAY));
					double pop = us.at("probabilityOfPrecipitation", t), wd = us.at("twentyFootWindSpeed", t), th = us.at("probabilityOfThunder", t);
					tb.add(new String[] { Texts.clock(h, clk12), Double.isNaN(pop) ? "–" : Math.round(pop) + "%", Double.isNaN(wd) ? "–" : kmh(wd), Double.isNaN(th) ? "–" : Math.round(th) + "%" });
				}
				out.add(table(new String[] { Tr.t("Hour", "Ora"), Tr.t("Rain", "Ploaie"), Tr.t("Wind 20 ft", "Vânt 6 m"), Tr.t("Thunder", "Oraje") }, tb));
				double q = us.sum("quantitativePrecipitation", ms - 3600000L, ms + 24 * 3600000L);
				out.add(new String[] { "v", Tr.t("Rain in 24 h: ", "Ploaie în 24 h: ") + (Double.isNaN(q) ? "–" : mm(q)) });
				out.add(new String[] { "s", Tr.t("The official forecast of the National Weather Service for a 2.5 km square (weather.gov).",
						"Prognoza oficială a National Weather Service pentru un pătrat de 2,5 km (weather.gov).") });
			} else if (id.equals("uDrought")) {
				out.add(new String[] { "t", Tr.t("D0 abnormally dry, D1 moderate, D2 severe, D3 extreme, D4 exceptional drought.",
						"D0 anormal de uscat, D1 secetă moderată, D2 severă, D3 extremă, D4 excepțională.") });
				out.add(new String[] { "t", Tr.t("The US Drought Monitor map comes out every Thursday", "Harta US Drought Monitor apare în fiecare joi")
						+ (us.droughtDate.length() > 0 ? " (" + us.droughtDate + ")." : ".") });
			} else if (id.equals("uFire") && us.hasGrid()) {
				double f = us.max("grasslandFireDangerIndex", ms, ms + 12 * 3600000L), rf = us.max("redFlagThreatIndex", ms, ms + 24 * 3600000L);
				double lal = us.max("lightningActivityLevel", ms, ms + 24 * 3600000L), th = us.max("probabilityOfThunder", ms, ms + 24 * 3600000L);
				out.add(new String[] { "v", Tr.t("Grass fire (12 h): ", "Incendiu pășuni (12 h): ") + fireWord(f) });
				out.add(new String[] { "v", Tr.t("Red flag index (24 h): ", "Indice „steag roșu” (24 h): ") + (Double.isNaN(rf) ? "–" : Long.toString(Math.round(rf))) });
				out.add(new String[] { "v", Tr.t("Lightning (1–6, 24 h): ", "Fulgere (1–6, 24 h): ") + (Double.isNaN(lal) ? "–" : Long.toString(Math.round(lal))) });
				out.add(new String[] { "v", Tr.t("Thunder chance (24 h): ", "Prob. oraje (24 h): ") + (Double.isNaN(th) ? "–" : Math.round(th) + "%") });
				out.add(new String[] { "t", Tr.t("A Red Flag Warning, when there is one, is among the warnings.", "Un Red Flag Warning, când există, apare între avertizări.") });
			} else if (id.equals("uHail") && us.reportsOk) {
				out.add(new String[] { "h", Tr.t("Reports today and yesterday, within 50 km", "Rapoarte azi și ieri, pe o rază de 50 km") });
				List<Tornadoes.Report> all = new java.util.ArrayList<Tornadoes.Report>(us.hail);
				all.addAll(us.wind);
				Tornadoes.sort(all);
				List<String[]> tb = new java.util.ArrayList<String[]>();
				for (Tornadoes.Report r : all) {
					boolean hail = us.hail.contains(r);
					String what = hail ? Tr.t("hail ", "grindină ") + (Double.isNaN(UsFarm.hailInches(r.scale)) ? r.scale
							: unitF ? String.format(java.util.Locale.US, "%.2f in", UsFarm.hailInches(r.scale)) : Math.round(UsFarm.hailInches(r.scale) * 25.4) + " mm")
							: Tr.t("wind ", "vânt ") + (r.scale.matches("\\d+") ? kmh(Integer.parseInt(r.scale) * 1.609344) : r.scale);
					Calendar c = (Calendar) now.clone();
					c.setTimeInMillis(r.time);
					String h = String.format(java.util.Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
					tb.add(new String[] { Texts.clock(h, clk12), what, dist(r.dist), r.place });
				}
				if (all.isEmpty()) out.add(new String[] { "t", Tr.t("No hail or damaging wind reported.", "Nicio grindină sau vânt puternic raportate.") });
				else out.add(table(new String[] { Tr.t("Hour", "Ora"), Tr.t("What", "Ce"), Tr.t("Dist.", "Dist."), Tr.t("Place", "Loc") }, tb));
				out.add(new String[] { "s", Tr.t("Source: NOAA Storm Prediction Center (spc.noaa.gov); the reports are preliminary.",
						"Sursa: NOAA Storm Prediction Center (spc.noaa.gov); rapoartele sunt preliminare.") });
			}
			return out;
		}
		int i = farm == null ? -1 : farm.nowIndex(now);
		if (i < 0) {
			out.add(new String[] { "t", farmMissing() });
			return out;
		}
		String today = Farm.date(now, 0);
		if (id.equals("fSpray")) {
			out.add(new String[] { "t", Tr.t("Good: wind 3–15 km/h, gusts under 25, no rain for 2 hours, under 28°, air humidity over 40%.",
					"Bun: vânt 3–15 km/h, rafale sub 25, fără ploaie 2 ore, sub 28°, umiditatea aerului peste 40%.")
					+ (crop != null ? " " + Tr.t("With a crop also: over 5 °C, drop drying (ΔT) 1.5–10.5 °C.", "Cu o cultură și: peste 5 °C, uscare picături (ΔT) 1,5–10,5 °C.") : "") });
			out.add(new String[] { "h", Tr.t("Next 24 hours", "Următoarele 24 de ore") });
			// The hours grouped while the verdict stays the same (short, Viorel).
			int end = Math.min(farm.size(), i + 24);
			List<String[]> tb = new java.util.ArrayList<String[]>();
			for (int j = i; j < end;) {
				int st = spray(j), k = j;
				while (k + 1 < end && spray(k + 1) == st) k++;
				String span = Texts.clock(farm.hourOf(j), clk12) + (k > j ? " – " + Texts.clock(farm.hourOf(k), clk12) : "");
				tb.add(new String[] { span, (st == 0 ? "✓ " : "✗ ") + sprayWhy(st) });
				j = k + 1;
			}
			out.add(table(new String[] { Tr.t("Hours", "Orele"), Tr.t("Spraying", "Stropit") }, tb));
		} else if (id.equals("fWater")) {
			out.add(new String[] { "t", Tr.t("Rain minus the water the soil and the plants give off (evapotranspiration ET0, FAO): below zero the soil dries.",
					"Ploaia minus apa pe care solul și plantele o pierd (evapotranspirația ET0, FAO): sub zero solul se usucă.") });
			out.add(new String[] { "h", Tr.t("By day", "Pe zile") });
			int t = farm.dayIndex(today);
			List<String[]> tb = new java.util.ArrayList<String[]>();
			for (int k = Math.max(0, t - 6); t >= 0 && k <= Math.min(farm.dDate.length - 1, t + 3); k++) {
				double e = farm.dEt0 != null && k < farm.dEt0.length ? farm.dEt0[k] : Double.NaN;
				double bal = nz(farm.dRain[k]) - (Double.isNaN(e) ? 0 : e);
				tb.add(new String[] { farm.dDate[k].substring(5) + (k > t ? " *" : ""), mm(nz(farm.dRain[k])), Double.isNaN(e) ? "–" : mm(e), Double.isNaN(e) ? "–" : soilMm(bal) });
			}
			out.add(table(new String[] { Tr.t("Day", "Ziua"), Tr.t("Rain", "Ploaie"), "ET0", Tr.t("Balance", "Bilanț") }, tb));
			out.add(new String[] { "t", Tr.t("* forecast", "* prognoză") });
		} else if (id.equals("fStorm")) {
			out.add(new String[] { "t", Tr.t("CAPE is the energy a storm can draw from the air: under 300 J/kg low, 300–1000 moderate, 1000–2500 high, over that very high.",
					"CAPE e energia pe care o furtună o poate lua din aer: sub 300 J/kg scăzut, 300–1000 moderat, 1000–2500 ridicat, peste, foarte ridicat.") });
			out.add(new String[] { "h", Tr.t("Next 24 hours, every 3 hours", "Următoarele 24 de ore, din 3 în 3") });
			List<String[]> tb = new java.util.ArrayList<String[]>();
			for (int j = i; j < i + 24 && j < farm.size(); j += 3) {
				double cp = farm.cape == null ? Double.NaN : farm.cape[j];
				tb.add(new String[] { Texts.clock(farm.hourOf(j), clk12), Double.isNaN(cp) ? "–" : Long.toString(Math.round(cp)), stormWord(Farm.stormLevel(cp)),
						Double.isNaN(farm.prob[j]) ? "–" : Math.round(farm.prob[j]) + "%" });
			}
			out.add(table(new String[] { Tr.t("Hour", "Ora"), "CAPE J/kg", Tr.t("Risk", "Risc"), Tr.t("Rain", "Ploaie") }, tb));
		} else if (id.equals("fGdd")) {
			out.add(new String[] { "t", Tr.t("The warmth the crops gathered: each day the mean of the high and the low (kept between 10 and 30 °C) minus 10. Maize needs about 1300–1500 from sowing to ripening.",
					"Căldura adunată de culturi: în fiecare zi media dintre maximă și minimă (ținute între 10 și 30 °C) minus 10. Porumbul are nevoie de circa 1300–1500 de la semănat la coacere.") });
			int t = farm.dayIndex(today);
			out.add(new String[] { "h", Tr.t("By week", "Pe săptămâni") });
			List<String[]> tb = new java.util.ArrayList<String[]>();
			for (int wk = 0; wk < 4 && t >= 0; wk++) {
				double sum = 0;
				int a = t - wk * 7 - 6, b = t - wk * 7;
				for (int k = Math.max(0, a); k <= b; k++) {
					double g = Farm.gdd(farm, k);
					if (!Double.isNaN(g)) sum += g;
				}
				if (b < 0) break;
				tb.add(new String[] { farm.dDate[Math.max(0, a)].substring(5) + " – " + farm.dDate[b].substring(5), gddText(sum) });
			}
			out.add(table(new String[] { Tr.t("Week", "Săptămâna"), Tr.t("Warmth", "Căldură") }, tb));
		} else {
			out.add(new String[] { "t", Tr.t("The model's outlook: the second week is less certain than the first.", "Perspectiva modelului: a doua săptămână e mai nesigură decât prima.") });
			int t = farm.dayIndex(today);
			List<String[]> tb = new java.util.ArrayList<String[]>();
			for (int k = Math.max(0, t + 1); t >= 0 && k < farm.dDate.length; k++)
				tb.add(new String[] { T.weekdayUp(farm.dDate[k], true), deg(farm.dMax[k]), deg(farm.dMin[k]), mm(nz(farm.dRain[k])) });
			out.add(table(new String[] { Tr.t("Day", "Ziua"), "Max", "Min", Tr.t("Rain", "Ploaie") }, tb));
		}
		out.add(new String[] { "s", srcOM() });
		return out;
	}

	/** The parcel's boxes in the bottom row (Viorel 2026-11-07), in this order. */
	/** A parcel box id ("pTemp", "pWind", ...), not "pollen" or "press" (v2.61). */
	static boolean pbox(String id) {
		return id.length() > 1 && id.charAt(0) == 'p' && Character.isUpperCase(id.charAt(1));
	}

	/** A box of the bottom row with details on tap in farmer mode: the parcel boxes and the rain of 24 hours. */
	static boolean farmInfo(String id) {
		return pbox(id) || xbox(id) || id.equals("r24");
	}

	static final String[] PARCEL_BOXES = { "pTemp", "pWind", "pDir", "pProb", "pHum", "pSoilM", "pSoilT" };

	/**
	 * The name over the line, up to the clock: a parcel's name is not made smaller than 28 units;
	 * longer, it is cut with "…" (the whole name shows with the coordinates, at a tap; Viorel 2026-11-07).
	 */
	private String headName(float maxw) {
		String l = place();
		if (parcel == null || g.width(true, 28, l) <= maxw) return l;
		String cut = l;
		while (cut.length() > 1 && g.width(true, 28, cut.trim() + "…") > maxw) cut = cut.substring(0, cut.length() - 1);
		return cut.trim() + "…";
	}

	private void setNow(float x, float y, float wd, float h) {
		nowArea[0] = x; nowArea[1] = y; nowArea[2] = wd; nowArea[3] = Math.max(0, h);
	}

	/** The water in the soil's 3–9 cm layer now (moisture × 60 mm) and its change over 24 hours; NaN when unknown. */
	public double[] soilWater() {
		double[] r = { Double.NaN, Double.NaN };
		if (farm == null || farm.soilM == null) return r;
		int cur = farm.nowIndex(now);
		if (cur < 0 || Double.isNaN(farm.soilM[cur])) return r;
		r[0] = farm.soilM[cur] * 60;
		if (cur >= 24 && !Double.isNaN(farm.soilM[cur - 24])) r[1] = (farm.soilM[cur] - farm.soilM[cur - 24]) * 60;
		return r;
	}

	/** The rain (mm) of the last 24 hours at the place shown, NaN when unknown. */
	public double rain24() {
		if (farm == null) return Double.NaN;
		return Farm.last24(farm, farm.nowIndex(now));
	}

	/** The short title of parcel box ID (the long one heads its bubble). */
	private String boxTitle(String id) {
		if (id.equals("pTemp")) return Tr.t("AIR", "AER");
		if (id.equals("pWind")) return Tr.t("WIND", "VÂNT");
		if (id.equals("pDir")) return Tr.t("DIRECTION", "DIRECȚIE");
		if (id.equals("pProb")) return Tr.t("RAIN", "PLOAIE");
		if (id.equals("pHum")) return Tr.t("HUMIDITY", "UMIDITATE");
		if (id.equals("pSoilM")) return Tr.t("SOIL", "SOL");
		return Tr.t("SOIL TEMP.", "TEMP. SOL");
	}

	private String parcelTitle(String id) {
		if (id.equals("pTemp")) return Tr.t("Air temperature", "Temperatura aerului");
		if (id.equals("pWind")) return Tr.t("Wind", "Vânt");
		if (id.equals("pDir")) return Tr.t("Wind direction", "Direcția vântului");
		if (id.equals("pProb")) return Tr.t("Chance of rain", "Șansa de ploaie");
		if (id.equals("pHum")) return Tr.t("Air humidity", "Umiditatea aerului");
		if (id.equals("pSoilM")) return Tr.t("Soil moisture", "Umiditatea solului");
		return Tr.t("Soil temperature", "Temperatura solului");
	}

	private static double first(double a, double b) {
		return Double.isNaN(a) ? b : a;
	}

	/** { value, line under it, second line } of parcel box ID. */
	private String[] parcelValues(String id) {
		int i = farm == null ? -1 : farm.nowIndex(now);
		boolean h = i >= 0;
		int di = h ? farm.dayIndex(farm.dateOf(i)) : -1;
		if (id.equals("pTemp")) {
			String lh = di >= 0 ? Tr.t("low ", "min ") + deg(farm.dMin[di]) + " · " + Tr.t("high ", "max ") + deg(farm.dMax[di]) : "";
			return new String[] { deg(first(farm != null ? farm.cTemp : Double.NaN, w.temp)), lh, "" };
		}
		if (!h) return new String[] { "–", Tr.t("no data", "fără date"), "" };
		if (id.equals("pWind"))
			return new String[] { kmh(first(farm.cWind, farm.wind[i])), Tr.t("gusts ", "rafale ") + kmh(first(farm.cGust, farm.gust[i])), "" };
		if (id.equals("pDir")) {
			double dd = first(farm.cDir, farm.dir[i]);
			int sh = Farm.windShift(farm, i, 12);
			String turn = sh >= 0 ? Tr.t("turns to ", "se întoarce spre ") + dir8(farm.dir[sh]) : Tr.t("steady for 12 hours", "stabilă 12 ore");
			String at = sh >= 0 ? Tr.t(" around ", " în jurul orei ").trim() + " " + Texts.clock(farm.hourOf(sh), clk12) : "";
			return new String[] { dir8(dd), turn, at };
		}
		if (id.equals("pProb")) {
			String day = di >= 0 ? Tr.t("today up to ", "azi până la ") + (Double.isNaN(farm.dPop[di]) ? "–" : Math.round(farm.dPop[di]) + "%") : "";
			String mmDay = di >= 0 && !Double.isNaN(farm.dRain[di]) ? mm(farm.dRain[di]) : "";
			return new String[] { Double.isNaN(farm.prob[i]) ? "–" : Math.round(farm.prob[i]) + "%", day, mmDay };
		}
		if (id.equals("pHum")) {
			double hu = first(farm.cHum, farm.hum[i]);
			return new String[] { Double.isNaN(hu) ? "–" : Math.round(hu) + "%", "", "" };
		}
		if (id.equals("pSoilM")) {
			double m = farm.soilM[i];
			String[] words = { Tr.t("dry", "uscat"), Tr.t("moderate", "potrivit"), Tr.t("moist", "umed"), Tr.t("very wet", "foarte umed") };
			int lv = Farm.soilLevel(m);
			return new String[] { Double.isNaN(m) ? "–" : Math.round(m * 100) + "%", lv >= 0 ? words[lv] : "", Tr.t("3–9 cm, estimated", "3–9 cm, estimat") };
		}
		return new String[] { deg(farm.soilT[i]), Tr.t("surface, estimated", "suprafață, estimat"), "" };
	}

	private void drawParcelBox(String id, float cx, float top, float bw) {
		String[] v = xbox(id) ? xValues(id) : parcelValues(id);
		if (v[1].length() == 0 && v[2].length() == 0) {
			// v4.00 (Viorel): a value alone (Humidity) sits in the middle of the box, both ways.
			float p = fit(true, 60, bw - 16, v[0]), mid = top + 46 + (184 - 46) / 2f;
			ctext(true, p, mid - p * 0.5f, cx, v[0], c.ink);
			return;
		}
		ctext(true, fit(true, 52, bw - 16, v[0]), top + 58, cx, v[0], c.ink);
		if (v[1].length() > 0) ctext(false, fit(false, 21, bw - 12, v[1]), top + 122, cx, v[1], c.ink);
		if (v[2].length() > 0) ctext(false, fit(false, 19, bw - 12, v[2]), top + 150, cx, v[2], c.dim);
	}

	/** Whether box K of the bottom row is the 24-hour precipitation one. */
	public boolean r24At(int k) {
		return k >= 0 && k < infoIds.size() && infoIds.get(k).equals("r24");
	}

	/** Parcel box K of the bottom row: its details for the bubble (as hourInfo). */
	public List<String[]> parcelInfo(int k) {
		List<String[]> out = new java.util.ArrayList<String[]>();
		if (w == null || k < 0 || k >= infoIds.size() || !farmInfo(infoIds.get(k))) return out;
		String id = infoIds.get(k);
		if (id.equals("r24")) return rain24Info();
		if (xbox(id)) return xInfo(id);
		out.add(new String[] { "title", parcelTitle(id) + " · " + place() });
		String[] v = parcelValues(id);
		out.add(new String[] { "V", v[0] });
		if (v[1].length() > 0 || v[2].length() > 0) out.add(new String[] { "v", v[1] + (v[1].length() > 0 && v[2].length() > 0 ? " · " : "") + v[2] });
		int i = farm == null ? -1 : farm.nowIndex(now);
		if (i < 0) {
			out.add(new String[] { "t", farmMissing() });
			return out;
		}
		out.add(new String[] { "h", Tr.t("Next 12 hours", "Următoarele 12 ore") });
		// v3.20: a table with lines (Viorel), the values with their units.
		String[] head;
		if (id.equals("pWind")) head = new String[] { Tr.t("Hour", "Ora"), Tr.t("Wind", "Vânt"), Tr.t("Gusts", "Rafale") };
		else if (id.equals("pDir")) head = new String[] { Tr.t("Hour", "Ora"), Tr.t("From", "Dinspre"), "°" };
		else if (id.equals("pProb")) head = new String[] { Tr.t("Hour", "Ora"), Tr.t("Chance", "Prob."), Tr.t("Amount", "Cant.") };
		else if (id.equals("pSoilM")) head = new String[] { Tr.t("Hour", "Ora"), Tr.t("Moisture", "Umid."), Tr.t("Soil", "Sol") };
		// v3.51 (Viorel): short column titles.
		else if (id.equals("pTemp")) head = new String[] { Tr.t("Hour", "Ora"), Tr.t("Air temp.", "Temp. aer") };
		else if (id.equals("pHum")) head = new String[] { Tr.t("Hour", "Ora"), Tr.t("Air hum.", "Umid. aer") };
		else if (id.equals("pSoilT")) head = new String[] { Tr.t("Hour", "Ora"), Tr.t("Soil temp.", "Temp. sol") };
		else head = new String[] { Tr.t("Hour", "Ora"), parcelTitle(id) };
		List<String[]> tb = new java.util.ArrayList<String[]>();
		String[] lv = { Tr.t("dry", "uscat"), Tr.t("moderate", "potrivit"), Tr.t("moist", "umed"), Tr.t("very wet", "foarte umed") };
		for (int j = i + 1; j <= i + 12 && j < farm.size(); j++) {
			String hr = Texts.clock(farm.hourOf(j), clk12);
			if (id.equals("pTemp")) tb.add(new String[] { hr, deg(farm.temp[j]) });
			else if (id.equals("pWind")) tb.add(new String[] { hr, kmh(farm.wind[j]), Double.isNaN(farm.gust[j]) ? "–" : kmh(farm.gust[j]) });
			else if (id.equals("pDir")) tb.add(new String[] { hr, dir8(farm.dir[j]), Double.isNaN(farm.dir[j]) ? "–" : Math.round(farm.dir[j]) + "°" });
			else if (id.equals("pProb")) tb.add(new String[] { hr, Double.isNaN(farm.prob[j]) ? "–" : Math.round(farm.prob[j]) + "%", mm(nz(farm.precip[j])) });
			else if (id.equals("pHum")) tb.add(new String[] { hr, Double.isNaN(farm.hum[j]) ? "–" : Math.round(farm.hum[j]) + "%" });
			else if (id.equals("pSoilM")) tb.add(new String[] { hr, Double.isNaN(farm.soilM[j]) ? "–" : Math.round(farm.soilM[j] * 100) + "%", Double.isNaN(farm.soilM[j]) ? "–" : lv[Farm.soilLevel(farm.soilM[j])] });
			else tb.add(new String[] { hr, deg(farm.soilT[j]) });
		}
		out.add(table(head, tb));
		if (id.startsWith("pSoil")) out.add(new String[] { "s", soilEst() });
		out.add(new String[] { "s", srcOM() });
		return out;
	}

	/** The precipitation of the last 24 hours: what it is, the total and the hours it fell, for the bubble. */
	public List<String[]> rain24Info() {
		List<String[]> out = new java.util.ArrayList<String[]>();
		out.add(new String[] { "title", Tr.t("Water in the soil", "Apa în sol") + " · " + place() });
		double[] sw = soilWater();
		out.add(new String[] { "V", Double.isNaN(sw[0]) ? "–" : mm(sw[0]) });
		out.add(new String[] { "v", Tr.t("In the soil now (3–9 cm): ", "În sol acum (3–9 cm): ")
				+ (Double.isNaN(sw[0]) ? "–" : mm(sw[0]) + " · " + Tr.t("moisture ", "umiditate ") + Math.round(sw[0] / 60 * 100) + "%") });
		out.add(new String[] { "h", Tr.t("Precipitation of the last 24 hours", "Precipitațiile din ultimele 24 de ore") });
		out.add(new String[] { "t", Tr.t("The water fallen on the ground in the last 24 hours (rain, sleet, melted snow) at the place shown, hour by hour.",
				"Apa căzută pe sol în ultimele 24 de ore (ploaie, lapoviță, zăpadă topită) la locul afișat, oră cu oră.") });
		double r = rain24();
		if (Double.isNaN(r)) {
			out.add(new String[] { "t", Tr.t("The data of the last 24 hours are being downloaded; tap again in a moment. If Open-Meteo is not answering, they come later by themselves.",
					"Datele ultimelor 24 de ore se descarcă; atinge din nou peste puțin timp. Dacă Open-Meteo nu răspunde, vin mai târziu singure.") });
			return out;
		}
		out.add(new String[] { "h", Tr.t("Total: ", "Total: ") + mm(r) });
		int cur = farm.nowIndex(now), n = 0;
		// The water kept by the soil (v2.62, Viorel): the change of the 3–9 cm layer's moisture, 60 mm thick.
		double m0 = farm.soilM == null ? Double.NaN : farm.soilM[cur - 24 >= 0 ? cur - 24 : cur - 23], m1 = farm.soilM == null ? Double.NaN : farm.soilM[cur];
		boolean soil = !Double.isNaN(m0) && !Double.isNaN(m1);
		if (soil) {
			String kept = soilMm((m1 - m0) * 60);
			out.add(new String[] { "v", Tr.t("Kept by soil (3–9 cm): ", "Reținută de sol (3–9 cm): ") + kept + " · "
					+ Tr.t("moisture ", "umiditate ") + Math.round(m0 * 100) + "% → " + Math.round(m1 * 100) + "%" });
		}
		for (int k = cur - 23; k <= cur; k++) if (nz(farm.precip[k]) >= 0.05) n++;
		if (n == 0) out.add(new String[] { "t", Tr.t("No precipitation in the last 24 hours.", "Fără precipitații în ultimele 24 de ore.") });
		else {
			out.add(new String[] { "h", Tr.t("Hours with precipitation", "Orele cu precipitații") });
			List<String[]> tb = new java.util.ArrayList<String[]>();
			for (int k = cur - 23; k <= cur; k++) {
				if (nz(farm.precip[k]) < 0.05) continue;
				int from = k - 1;
				String a = from >= 0 ? Texts.clock(farm.hourOf(from), clk12) : "", b = Texts.clock(farm.hourOf(k), clk12);
				String sk = "–";
				if (soil && k >= 1 && !Double.isNaN(farm.soilM[k]) && !Double.isNaN(farm.soilM[k - 1]))
					sk = soilMm((farm.soilM[k] - farm.soilM[k - 1]) * 60);
				tb.add(soil ? new String[] { a + "–" + b, mm(farm.precip[k]), sk } : new String[] { a + "–" + b, mm(farm.precip[k]) });
			}
			out.add(table(soil ? new String[] { Tr.t("Hours", "Orele"), Tr.t("Water", "Apă"), Tr.t("Soil", "Sol") } : new String[] { Tr.t("Hours", "Orele"), Tr.t("Water", "Apă") }, tb));
		}
		if (soil) out.add(new String[] { "t", Tr.t("“Kept by the soil”: how much the water in the soil's 3–9 cm layer grew (or fell, with −); the rest ran off, evaporated or went deeper.",
				"„Reținută de sol”: cât a crescut (sau a scăzut, cu −) apa din stratul de sol de 3–9 cm; restul s-a scurs, s-a evaporat sau a ajuns mai adânc.") });
		out.add(new String[] { "s", Tr.t("An estimate from the weather models, not a rain-gauge measurement at the place.",
				"Estimare din modelele meteo, nu o măsurătoare de pluviometru în acel loc.") });
		out.add(new String[] { "s", srcOM() });
		return out;
	}

	/** Water in mm with its sign, for the soil's change (inches in the US). */
	private String soilMm(double v) {
		if (Math.abs(v) < 0.05) return "0 " + (unitF ? "in" : "mm");
		return (v > 0 ? "+" : "−") + mm(Math.abs(v));
	}

	// --- Helpers ---------------------------------------------------------------------

	private String t(double c) {
		long v = Math.round(unitF ? c * 9 / 5 + 32 : c);
		return Long.toString(v);
	}

	private static String upper(String s) {
		return s.toUpperCase();
	}

	/** v5.00 (Viorel, "Opțiunea 3"): a round glass button. */
	/** v2.160 (Viorel): the size of the header's round buttons (⚙︎, Localități): as the X of the ⚙︎ window (42 dp). */
	static final float HB = 78;

	/** A header button as the X of the ⚙︎ window: a full disc, the ink faint over the glass, no edge. */
	private int discColor() {
		return mix(glass(), c.ink, dark ? 0.12f : 0.08f);
	}

	private void disc(float[] b) {
		// v2.190 (Viorel): the same fine 3D look as the capsule's buttons.
		float x = b[0], y = b[1], w = b[2], h = b[3], r = w / 2;
		g.roundRect(x, y + 3, w, h, r, alpha(Gfx.BLACK, dark ? 0.4f : 0.14f));
		g.roundRect(x, y, w, h, r, discColor());
		g.roundRect(x + 8, y + 4, w - 16, h * 0.36f, r * 0.7f, alpha(Gfx.WHITE, dark ? 0.06f : 0.45f));
	}

	private void button(float[] b) {
		float r = Math.min(b[2], b[3]) / 2;
		g.roundRect(b[0], b[1], b[2], b[3], r, edge());
		g.roundRect(b[0] + 1.5f, b[1] + 1.5f, b[2] - 3, b[3] - 3, r - 1.5f, glass());
	}

	// --- v5.00 (Viorel, "Opțiunea 3"): frosted-glass cards on the page ---------------------

	private static int mix(int a, int b, float f) {
		int r = (int) (((a >> 16) & 255) * (1 - f) + ((b >> 16) & 255) * f), gg = (int) (((a >> 8) & 255) * (1 - f) + ((b >> 8) & 255) * f),
				bl = (int) ((a & 255) * (1 - f) + (b & 255) * f);
		return 0xFF000000 | (r << 16) | (gg << 8) | bl;
	}

	/** A card's fill: a little lighter than the page in the dark, nearly white in the light. */
	private int glass() {
		// v2.180: the cards take the theme's card colour (bg_card), the edge its border (border_card).
		return c.card;
	}

	/** A card's soft glass edge (v5.21, Viorel: the frosted-glass look back, a little clearer than v5.10). */
	private int edge() {
		return c.line;
	}

	/** Thin lines inside the cards. */
	private int rule() {
		return mix(glass(), c.ink, dark ? 0.16f : 0.13f);
	}

	/** A glass card X Y W H with corners R. */
	private void card(float x, float y, float w, float h, float r) {
		g.roundRect(x, y, w, h, r, edge());
		g.roundRect(x + 1.5f, y + 1.5f, w - 3, h - 3, r - 1.5f, glass());
	}

	private void ltext(boolean bold, float px, float top, float left, String s, int color) {
		g.text(bold, px, top, left, s, color);
	}

	/** Right edge at RIGHT; returns the left edge. */
	private float rtext(boolean bold, float px, float top, float right, String s, int color) {
		float x = right - g.width(bold, px, s);
		g.text(bold, px, top, x, s, color);
		return x;
	}

	private void ctext(boolean bold, float px, float top, float cx, String s, int color) {
		g.text(bold, px, top, cx - g.width(bold, px, s) / 2, s, color);
	}

	/** The largest size up to PX at which S fits in MAXW. */
	/** v3.021: a list for the PC test (tools/robolectric): each text of this screen that had to be drawn smaller than asked. Null in the app. */
	public static java.util.List<String> fitLog;

	private float fit(boolean bold, float px, float maxw, String s) {
		float asked = px;
		while (px > 14 && g.width(bold, px, s) > maxw) px = px * 92 / 100;
		if (fitLog != null && px < asked - 0.01f) fitLog.add(Math.round(100 * px / asked) + "%\t" + s);
		return px;
	}

	/** Box title in the header band (white on black; dark on ivory in the dark theme): capitals at about 3/4 of the band, drawn twice 1 unit apart. */
	private void head(float top, float h, float cx, float maxw, String s, float px) {
		// v5.00: a small grey label in the card (no band).
		float p = fit(true, (px > 0 ? px : (h - 4) * 76 / 100) * 0.74f, maxw - 1, s);
		float x = cx - g.width(true, p, s) / 2, y = top + h / 2 - p * 485 / 1000 + 4;
		g.text(true, p, y, x, s, c.dim);
	}

	/** Frame with rounded corners, a 2-unit outline and a header band HD high. */
	private void box(float x, float y, float w, float h, float hd) {
		// v5.00 (Viorel): a glass card; the title is a small label in it (head), no band.
		card(x, y, w, h, 24);
	}

	/**
	 * v3.70 (Viorel): in portrait, on phones with the camera in the screen (Android 9+), the band
	 * of the camera (BAND units high, its top at BAND_TOP, above the page) holds the clock and the
	 * connection at the right and the date at the left; the middle stays free for the camera.
	 */
	public float band, bandTop;
	/** v3.91: the page is drawn this many units higher (WeatherView); the camera band stays above it. */
	public float lift;
	/** v2.140 (Viorel): pixels per unit (WeatherView), and the band's clock and date as last drawn, in pixels, for TopBand (the same size everywhere). */
	public float unitPx;
	public static float bandClockPx, bandDatePx;

	private void drawBand() {
		float top = lift - band, mid = top + band / 2;
		int h = now.get(Calendar.HOUR_OF_DAY), m = now.get(Calendar.MINUTE);
		float px = Math.min(44, band * 0.62f), right = cw - 40;
		String hm = clk12 ? (h % 12 == 0 ? 12 : h % 12) + String.format(":%02d", m) : String.format("%02d:%02d", h, m);
		float y = mid - px * 0.45f;
		if (clk12) {
			String pm = h < 12 ? "AM" : "PM";
			float pp = px * 0.44f, pw = g.width(true, pp, pm);
			ltext(true, pp, y + px * 0.81f - pp * 0.81f, right - pw, pm, c.ink);
			right -= pw + 4;
		}
		rtext(true, px, y, right, hm, c.ink);
		clockLeft = right - g.width(true, px, hm);
		if (net >= 0) {
			float nh = px * 0.64f;
			clockLeft = netAt(clockLeft - 12, mid - nh / 2, nh);
		}
		String d = T.date(now);
		float dp = fit(false, Math.min(28, band * 0.42f), Math.max(120, cw / 2 - 90 - 40), d);
		ltext(false, dp, mid - dp * 0.5f, 40, d, c.ink);
		if (unitPx > 0) {
			bandClockPx = px * unitPx;
			bandDatePx = Math.min(28, band * 0.42f) * unitPx;
		}
	}

	private void drawClock() {
		int h = now.get(Calendar.HOUR_OF_DAY), m = now.get(Calendar.MINUTE);
		float right = cw - 40;
		if (clk12) {
			String pm = h < 12 ? "AM" : "PM";
			int h12 = h % 12 == 0 ? 12 : h % 12;
			float pw = g.width(true, 22, pm);
			rtext(true, 50, 17, right - pw - 4, h12 + String.format(":%02d", m), c.ink);
			ltext(true, 22, 17 + 50 * 81 / 100 - 18, right - pw, pm, c.ink);
		} else {
			rtext(true, 50, 17, right, String.format("%02d:%02d", h, m), c.ink);
		}
		String hm = clk12 ? (h % 12 == 0 ? 12 : h % 12) + String.format(":%02d", m) : String.format("%02d:%02d", h, m);
		clockLeft = right - g.width(true, 50, hm) - (clk12 ? g.width(true, 22, "PM") + 4 : 0);
		if (net >= 0) clockLeft = netAt(clockLeft - 14, 25, 32);
	}

	/**
	 * v3.00 (Viorel): the connection in a box X Y W H: Wi-Fi (3 arcs and a dot), mobile data (4
	 * bars), another network (a globe), none (the Wi-Fi drawing dim and struck through).
	 */
	private static int faint(int col) {
		return (col & 0xFFFFFF) | 0x48000000;
	}

	/**
	 * v3.80: the connection icon H high, its top at Y and its right edge at RIGHT, with its kind
	 * before it ("6" for Wi-Fi 6, "5G"…); returns its left edge.
	 */
	private float netAt(float right, float y, float h) {
		float f = h / 32, wd = 36 * f, x = right - wd;
		drawNet(x, y, wd, h);
		if ((net == 1 || net == 2) && netTag.length() > 0) {
			float tp = h * 0.8f, tw = g.width(true, tp, netTag);
			x -= tw + 5 * f;
			ltext(true, tp, y + h - tp * 0.81f, x, netTag, c.ink);
		}
		return x;
	}

	private void drawNet(float x, float y, float wd, float h) {
		int col = net == 0 ? c.dim : c.ink;
		float f = h / 32; // v3.70: smaller in the camera band
		if (net == 1 || net == 0) {
			float cx = x + wd / 2, cy = y + h - 3 * f;
			// v3.80: the arcs that the signal reaches are full, the others faint.
			int lit = net == 0 || netLevel < 0 ? 3 : new int[] { 0, 1, 1, 2, 3 }[netLevel];
			for (int k = 1; k <= 3; k++) g.arc(cx, cy, k * 9.5f * f, 225, 90, 4 * f, k <= lit ? col : faint(col));
			g.roundRect(cx - 3.5f * f, cy - 3.5f * f, 7 * f, 7 * f, 3.5f * f, col);
			if (net == 0) g.poly(new float[] { x + 2, y + h - 1, x + 5, y + h + 2, x + wd - 2, y + 1, x + wd - 5, y - 2 }, c.ink);
		} else if (net == 2) {
			float bw = 6 * f, gap = 3.3f * f, x0 = x + (wd - 4 * bw - 3 * gap) / 2;
			for (int k = 0; k < 4; k++) {
				float bh = h * (k + 1) / 4f;
				g.rect(x0 + k * (bw + gap), y + h - bh, bw, bh, netLevel < 0 || k < netLevel ? col : faint(col));
			}
		} else {
			float cx = x + wd / 2, cy = y + h / 2, r = Math.min(wd, h) / 2 - 2;
			g.arc(cx, cy, r, 0, 360, 3 * f, col);
			g.rect(cx - r, cy - 1.5f, 2 * r, 3, col);
			g.rect(cx - 1.5f, cy - r, 3, 2 * r, col);
		}
	}

	// --- Current weather ---------------------------------------------------------------

	private float icLeft = 0, icRight = 758, icTop = 0, icPct = 100;

	/**
	 * v3.70: the big icon of the weather now moves while ICON_T runs from 0 to 1 (WeatherView,
	 * 3 seconds when the screen opens or the weather changes); BIG_ICON is the one drawn.
	 */
	public float iconT = 1;
	private boolean nowIcon, dayIcon;

	/** v3.90 (Viorel): the icons of the day boxes move with the big one. */
	private void dayIcon(String icon, float x, float y, float s) {
		dayIcon = true;
		drawIcon(icon, x, y, s);
		dayIcon = false;
	}
	public String bigIcon;

	private void drawIcon(String icon, float x, float y, float s) {
		if (WxIcon.has(icon)) {
			if (nowIcon) bigIcon = icon;
			WxIcon.draw(g, icon, x, y, s, iconT, Theme.icon(dark)); // v4.00 (Viorel): every weather icon moves
		} else g.icon("icons/" + icon + ".png", x, y, s, s, c.ink);
	}

	/** Where the drawing of ICON is in its 200 x 200 square. */
	private static float[] centre(String icon) {
		float[] b = WxIcon.box(icon);
		if (b != null) return b;
		for (String c : CENTRE) {
			String[] p = c.split(" ");
			if (p[0].equals(icon)) return new float[] { Float.parseFloat(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3]), Float.parseFloat(p[4]) };
		}
		return new float[] { 0, 0, 200, 200 };
	}

	/**
	 * The icon with the middle of its drawing at CX CY, as large as fits: at most SIZE, the
	 * drawing at most HALF_H above and below CY and MAXW wide.
	 */
	private void drawIconC(String icon, float cx, float cy, float size, float halfH, float maxw) {
		float[] cb = centre(icon);
		float x0 = cb[0], y0 = cb[1], x1 = cb[2], y1 = cb[3];
		float s = size, dh = y1 - y0, dw = x1 - x0;
		if (s * dh / 200 > halfH * 2) s = halfH * 2 * 200 / dh;
		if (s * dw / 200 > maxw) s = maxw * 200 / dw;
		s = s * icPct / 100;
		float x = cx - s * (x0 + x1) / 400;
		// Keep the drawing itself (not its file's square) between IC_LEFT and IC_RIGHT.
		if (x + s * x0 / 200 < icLeft) x = icLeft - s * x0 / 200;
		if (x + s * x1 / 200 > icRight) x = icRight - s * x1 / 200;
		float y = cy - s * (y0 + y1) / 400;
		if (y < icTop) y = icTop;
		nowIcon = true;
		drawIcon(icon, x, y, s);
		nowIcon = false;
	}

	// Measured temperature: size, minus, digits, unit.
	private float tp, tMw, tWn, tGap, tWu, tU, tW, tD;
	/** Size of the unit letter and of the "°" in hundredths of the digits' size (smaller when stacked). */
	private int uPct = 43, dPct = 43;
	private boolean tNeg;
	private String tN;

	private void tempSize(float px, float maxw) {
		tN = t(w.temp);
		tNeg = tN.startsWith("-");
		if (tNeg) tN = tN.substring(1);
		tp = px;
		while (true) {
			tU = tp * uPct / 100;
			tD = tp * dPct / 100;
			tWn = g.width(true, tp, tN);
			tWu = g.width(true, tU, unitF ? "F" : "C");
			tGap = tp / 25;
			tMw = tNeg ? tp * 64 * 42 / 10000 : 0;
			tW = tMw + tWn + tGap + tWu;
			if (tW <= maxw || tp < 60) break;
			tp = tp * 94 / 100;
		}
	}

	/** Minus bar, digits, a small "°" level with their top and the unit on their baseline. */
	private void drawTempAt(float left, float base) {
		float dh = tp * 64 / 100, x = left;
		if (tNeg) {
			float mt = Math.max(4, dh * 75 / 1000);
			g.rect(x, base - dh / 2 - mt / 2, dh * 30 / 100, mt, c.ink);
			x += tMw;
		}
		g.text(true, tp, base - tp * 81 / 100, x, tN, c.ink);
		x += tWn + tGap;
		g.text(true, tD, base - dh - tD * 17 / 100, x, "°", c.ink);
		g.text(true, tU, base - tU * 81 / 100, x, unitF ? "F" : "C", c.ink);
	}

	/**
	 * Portrait: the icon on top and the temperature under it, both centred across, the two
	 * together centred between TOP and BOT; smaller when they do not fit.
	 */
	private void drawNowStack(String icon, float l, float top, float r, float bot) {
		float[] cb = centre(icon);
		float y0 = cb[1], y1 = cb[3];
		uPct = 34;
		dPct = 27;
		float s = 400, px = 348, room = bot - top - 40, cx = (l + r) / 2;
		while (true) {
			tempSize(px, r - l - 40);
			float tot = s * (y1 - y0) / 200 + tp * 15 / 100 + tp * 64 / 100;
			if (tot <= room || s < 120) break;
			s = s * 94 / 100;
			px = px * 94 / 100;
		}
		float ih = s * (y1 - y0) / 200, gap = tp * 15 / 100, dh = tp * 64 / 100, tot = ih + gap + dh;
		float bt = top + 20 + (room - tot) / 2;
		// The drawing itself starts at BT; no clamp on the file's top (its drawing may sit low in it).
		icLeft = l; icRight = r; icPct = 100; icTop = -100000;
		drawIconC(icon, cx, bt + ih / 2, s, ih / 2 + 1, r - l);
		icTop = 0;
		drawTempAt(cx - tW / 2, bt + ih + gap + dh);
		uPct = 43;
		dPct = 43;
	}

	/**
	 * v3.80 (Viorel): the room split in two: the temperature centred in the left half, the icon
	 * centred in the right half. v5.32 (Viorel): on phone and tablet, portrait and landscape, each
	 * one smaller than its half, so the gap from the outer edge to it equals the gap from it to the
	 * middle (no more touching in the middle), and both centred top to bottom.
	 */
	private void drawNowSplit(String icon, float l, float top, float r, float bot) {
		float mid = (l + r) / 2, hw = (r - l) / 2, cy = (top + bot) / 2, room = bot - top;
		float maxW = hw * 0.74f, maxH = room * 0.78f;
		uPct = 34;
		dPct = 27;
		tempSize(maxH * 100 / 64, maxW);
		float dh = tp * 64 / 100;
		drawTempAt(l + (hw - tW) / 2, cy + dh / 2);
		// The drawing (not its file's square) fits the room: no clamp on the square's top.
		icLeft = mid + 2; icRight = r; icPct = 100; icTop = -100000;
		drawIconC(icon, mid + hw / 2, cy, 2000, Math.min(maxH / 2, dh * 0.75f), maxW);
		icTop = 0;
		uPct = 43;
		dPct = 43;
	}

	/** v5.33 (Viorel): tablet landscape: the room in two rows, the icon centred in the upper one, the temperature centred in the lower one. */
	private void drawNowRows(String icon, float l, float top, float r, float bot) {
		float cx = (l + r) / 2, hh = (bot - top) / 2, maxW = (r - l) * 0.74f, maxH = hh * 0.78f;
		uPct = 34;
		dPct = 27;
		tempSize(maxH * 100 / 64, maxW);
		float dh = tp * 64 / 100;
		drawTempAt(cx - tW / 2, top + hh * 1.5f + dh / 2);
		icLeft = l; icRight = r; icPct = 100; icTop = -100000;
		drawIconC(icon, cx, top + hh / 2, 2000, maxH / 2, maxW);
		icTop = 0;
		uPct = 43;
		dPct = 43;
	}

	/** No warnings: the temperature right-aligned on the middle, the icon centred in the right half. */
	private void drawNowSide(String icon, float l, float top, float r, float bot) {
		float mid = (l + r) / 2, cy = (top + bot) / 2 + 20, hw = (r - l) / 2;
		icLeft = mid + 2; icRight = r; icPct = 100; icTop = top + 60;
		drawIconC(icon, mid + hw / 2, cy, 320, (bot - top) / 2 - 40, hw - 30);
		icTop = 0;
		tempSize(252, hw - 12);
		float dh = tp * 64 / 100;
		drawTempAt(mid + 2 - tW, cy + dh / 2);
	}

	// --- Warnings ------------------------------------------------------------------------

	/** The warnings of one code (level) merged: the types and the whole period. */
	private static final class WarnGroup {
		int level;
		/** US (National Weather Service) warnings: Advisory / Watch / Warning instead of the codes. */
		boolean nws;
		/** The app's own information box (v3.10, Europe): TYPES is its key, VAL the lowest temperature or the strongest gust. */
		boolean own;
		double val = Double.NaN;
		String types = "";
		long from = Long.MAX_VALUE, until;
	}

	/** The active warnings, one group per code, red first. */
	private List<WarnGroup> warnGroups() {
		List<WarnGroup> gs = new java.util.ArrayList<WarnGroup>();
		if (warns == null) return gs;
		long nowMs = now.getTimeInMillis();
		for (int lv = 3; lv >= 1; lv--) {
			WarnGroup gr = new WarnGroup();
			gr.level = lv;
			for (Warnings.Warn wr : warns) {
				if (wr.until <= nowMs || Math.min(3, Math.max(1, wr.level)) != lv) continue;
				String ty = wr.nws ? Nws.phenomenonShown(wr.type) : wr.type;
				if (wr.nws) gr.nws = true;
				if (!(", " + gr.types + ",").contains(", " + ty + ",")) gr.types += (gr.types.length() > 0 ? ", " : "") + ty;
				gr.from = Math.min(gr.from, wr.from);
				gr.until = Math.max(gr.until, wr.until);
			}
			if (gr.types.length() > 0) gs.add(gr);
		}
		gs.addAll(ownGroups());
		return gs;
	}

	/**
	 * v3.10 (Viorel): in Europe, information boxes like the NWS advisories in the US, worked out by
	 * the app from the next 25 hours of the forecast: frost, freeze (spring and autumn only), fog,
	 * freezing rain, strong wind. Left out when an official warning already covers it.
	 */
	private List<WarnGroup> ownGroups() {
		List<WarnGroup> out = new java.util.ArrayList<WarnGroup>();
		if (w == null || city == null || city.us() || w.tileTemp.length == 0) return out;
		String off = "";
		long nowMs = now.getTimeInMillis();
		if (warns != null) for (Warnings.Warn wr : warns) if (!wr.nws && wr.until > nowMs) off += wr.type + ",";
		int mon = now.get(Calendar.MONTH) + 1;
		boolean grow = (mon >= 3 && mon <= 5) || (mon >= 9 && mon <= 11);
		int n = Math.min(w.tileTemp.length, 25);
		double[] code = new double[n], day = new double[n];
		for (int k = 0; k < n; k++) {
			code[k] = k < w.tileCode.length ? w.tileCode[k] : 0;
			day[k] = k < w.tileDay.length && !w.tileDay[k] ? 0 : 1;
		}
		List<OwnHit> hits = ownHits(w.tileTemp, w.tileCloud, w.tileWind, w.tileGust, code, day, 0, n, mon, off);
		Calendar h0 = (Calendar) now.clone();
		h0.set(Calendar.MINUTE, 0); h0.set(Calendar.SECOND, 0); h0.set(Calendar.MILLISECOND, 0);
		long t0 = h0.getTimeInMillis();
		for (OwnHit h : hits) {
			WarnGroup gr = new WarnGroup();
			gr.own = true;
			gr.level = 1;
			gr.types = h.key;
			gr.from = Math.max(nowMs, t0 + h.a * 3600000L);
			gr.until = t0 + (h.b + 1) * 3600000L;
			gr.val = h.val;
			out.add(gr);
		}
		return out;
	}

	/** One own information found in the forecast: its kind, first and last hour (indexes), value. */
	public static final class OwnHit {
		public String key;
		public int a, b;
		public double val;
	}

	/**
	 * The own information of the hours FROM .. FROM+N-1 (v3.10 rules; v3.20 shared with the parcels'
	 * notices): MONTH 1–12, OFF = the types of the official warnings in force (they win).
	 */
	public static List<OwnHit> ownHits(double[] temp, double[] cloud, double[] wind, double[] gust, double[] code, double[] day, int from, int n, int month, String off) {
		boolean grow = (month >= 3 && month <= 5) || (month >= 9 && month <= 11);
		String[] keys = { "freeze", "frost", "fog", "ice", "wind" };
		int[] a = new int[5], b = new int[5], cnt = new int[5];
		double[] val = { 99, 99, 0, 0, 0 };
		java.util.Arrays.fill(a, -1);
		boolean rime = false;
		for (int k = from; k < from + n && k < temp.length; k++) {
			double t = temp[k], cl = at(cloud, k), wi = at(wind, k), gu = at(gust, k), cd = at(code, k);
			if (Double.isNaN(t)) continue;
			int c = Double.isNaN(cd) ? 0 : (int) Math.round(cd);
			boolean night = !Double.isNaN(at(day, k)) && at(day, k) < 0.5;
			boolean[] hit = new boolean[5];
			hit[0] = grow && t <= -2;
			hit[1] = grow && night && t <= (Double.isNaN(cl) ? 2 : 3) && t > -2 && (Double.isNaN(cl) || cl < 40) && (Double.isNaN(wi) || wi < 12);
			hit[2] = c == 45 || c == 48;
			hit[3] = c == 56 || c == 57 || c == 66 || c == 67;
			hit[4] = !Double.isNaN(gu) && gu >= 65;
			if (c == 48) rime = true;
			for (int i = 0; i < 5; i++) {
				if (!hit[i]) continue;
				if (a[i] < 0) a[i] = k;
				b[i] = k;
				cnt[i]++;
				if (i < 2) val[i] = Math.min(val[i], t);
				if (i == 4) val[i] = Math.max(val[i], gu);
			}
		}
		if (cnt[0] > 0) cnt[1] = 0;
		if (cnt[2] < 2 || off.contains("fog")) cnt[2] = 0;
		if (off.contains("snow")) cnt[3] = 0;
		if (off.contains("wind")) cnt[4] = 0;
		if (off.contains("low-temperature")) cnt[0] = 0;
		List<OwnHit> out = new java.util.ArrayList<OwnHit>();
		for (int i = 0; i < 5; i++) {
			if (cnt[i] == 0) continue;
			OwnHit h = new OwnHit();
			h.key = i == 2 && rime ? "rime" : keys[i];
			h.a = a[i] - from;
			h.b = b[i] - from;
			h.val = val[i];
			out.add(h);
		}
		return out;
	}

	private static double at(double[] v, int k) {
		return k < v.length ? v[k] : Double.NaN;
	}

	/** The name of an own information box. */
	public static String ownName(String key) {
		if (key.equals("freeze")) return Tr.t("FREEZE", "ÎNGHEȚ");
		if (key.equals("frost")) return Tr.t("FROST", "BRUMĂ");
		if (key.equals("rime")) return Tr.t("FREEZING FOG", "CEAȚĂ CU CHICIURĂ");
		if (key.equals("fog")) return Tr.t("FOG", "CEAȚĂ");
		if (key.equals("ice")) return Tr.t("FREEZING RAIN", "POLEI");
		return Tr.t("STRONG WIND", "VÂNT TARE");
	}

	private List<String[]> ownInfo(WarnGroup gr, List<String[]> out) {
		String k = gr.types, name = ownName(k);
		out.add(new String[] { "title", Tr.t("Information", "Informare") + " · " + name.substring(0, 1) + name.substring(1).toLowerCase() });
		String what;
		if (k.equals("freeze")) what = Tr.t("Temperatures of −2° and lower: crops, blossoms and vegetables left uncovered can freeze.", "Temperaturi de −2° și mai jos: culturile, florile și legumele neprotejate pot îngheța.");
		else if (k.equals("frost")) what = Tr.t("A clear, calm night with 3° or less: frost can form and burn tender plants.", "Noapte senină și fără vânt, cu 3° sau mai puțin: se poate forma brumă, care arde plantele sensibile.");
		else if (k.equals("rime")) what = Tr.t("Fog that leaves rime on trees, wires and roads: low visibility and slippery spots.", "Ceață care depune chiciură pe copaci, fire și drumuri: vizibilitate redusă și porțiuni alunecoase.");
		else if (k.equals("fog")) what = Tr.t("Fog for several hours: visibility can drop a lot. Drive carefully.", "Ceață câteva ore: vizibilitatea poate scădea mult. Conduceți cu atenție.");
		else if (k.equals("ice")) what = Tr.t("Rain or drizzle that freezes on the ground: slippery roads and pavements, ice on plants and wires.", "Ploaie sau burniță care îngheață la sol: drumuri și trotuare alunecoase, gheață pe plante și fire.");
		else what = Tr.t("Strong gusts: secure loose objects, watch for falling branches; not a time for spraying.", "Rafale puternice: fixați obiectele, atenție la crengi; nu e momentul pentru stropit.");
		// v4.50: the value first, then the interval and what it means.
		if (k.equals("freeze") || k.equals("frost")) out.add(new String[] { "V", Tr.t("Lowest: ", "Minima: ") + t(gr.val) + "°" });
		else if (k.equals("wind")) out.add(new String[] { "V", Tr.t("Strongest gust: ", "Rafala cea mai puternică: ") + kmh(gr.val) });
		else {
			List<String[]> v = warnValues(k.equals("ice") ? "snow-ice" : "fog", gr.from, gr.until);
			if (!v.isEmpty()) out.add(v.get(0));
		}
		out.add(new String[] { "v", Tr.t("Interval: ", "Interval: ") + T.weekdayTime(gr.from, clk12) + " – " + T.weekdayTime(gr.until, clk12) });
		out.add(new String[] { "t", what });
		if (k.equals("freeze") || k.equals("frost"))
			out.add(new String[] { "t", Tr.t("Shown only in spring (March–May) and autumn (September–November).", "Apare doar primăvara (martie–mai) și toamna (septembrie–noiembrie).") });
		out.add(new String[] { "s", Tr.t("Worked out by the app from the Open-Meteo forecast, like the NWS advisories in the US; not an official warning.", "Calculată de aplicație din prognoza Open-Meteo, ca informările NWS din SUA; nu e o avertizare oficială.") });
		return out;
	}

	/** v2.030: the earthquake of the row's first box (null when none), for its bubble with the map. */
	public Quakes.Quake mainQuake() {
		List<Quakes.Quake> l = quakeBoxes();
		if (l.isEmpty()) return null;
		return l.get(Math.max(0, Math.min(quakeSel, l.size() - 1)));
	}

	/** v2.112: which earthquake box the information shows (0: the newest). */
	public int quakeSel;

	/** v2.112: how many earthquake boxes the warnings' row starts with. */
	public int quakeCount() {
		return quakeBoxes().size();
	}

	/**
	 * v2.112 (Viorel, a M3.1 after the M5.7 of the same day was not shown): one box for each
	 * earthquake of the last 24 hours, the newest first.
	 */
	private List<Quakes.Quake> quakeBoxes() {
		List<Quakes.Quake> l = new ArrayList<Quakes.Quake>();
		if (quakes == null) return l;
		long t = now.getTimeInMillis();
		for (Quakes.Quake q : quakes) if (t - q.time <= Quakes.WINDOW_MS) l.add(q);
		java.util.Collections.sort(l, new java.util.Comparator<Quakes.Quake>() {
			public int compare(Quakes.Quake a, Quakes.Quake b) {
				return a.time > b.time ? -1 : a.time < b.time ? 1 : 0;
			}
		});
		return l;
	}

	/** v2.030: HH:MM of MS in the town's time. */
	public String qhm(long ms) {
		Calendar k = Zone.now();
		k.setTimeInMillis(ms);
		return Texts.clock(String.format("%02d:%02d", k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE)), clk12);
	}

	/** v2.030: the intensity levels drawn as circles on the earthquake's map (at most 3, the strongest first). */
	public static int[] quakeLevels(Quakes.Quake q) {
		int top = (int) Math.round(Quakes.intensity(q.mag, Math.max(5, q.depth)));
		java.util.List<Integer> l = new java.util.ArrayList<Integer>();
		for (int lv = Math.min(12, top); lv >= 2 && l.size() < 3; lv--) if (Quakes.ringKm(q.mag, q.depth, lv) > 1 && (lv >= 3 || l.size() < 2)) l.add(lv);
		int[] a = new int[l.size()];
		for (int i = 0; i < a.length; i++) a[i] = l.get(i);
		return a;
	}

	/** v2.030: the colour of intensity LV on the map and in its legend. */
	public static int levelColor(int lv) {
		return lv >= 7 ? 0xFFDC2626 : lv == 6 ? 0xFFEF4444 : lv == 5 ? 0xFFF97316 : lv == 4 ? 0xFFFACC15 : lv == 3 ? 0xFF60A5FA : 0xFF94A3B8;
	}

	/** v2.030: what intensity LV means, with a capital. */
	public String feltCap(int lv) {
		String w = feltWords(lv);
		return w.length() == 0 ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1);
	}

	/**
	 * v2.030 (Viorel, the quake of 2026-11-18): the texts of the earthquake's bubble with the map:
	 * { title, when and depth, magnitude, its type, distance, from where, depth, its kind, felt
	 * (roman), felt title, felt words, source, "official", first value, note title, note, epicentre,
	 * big map, map header, map sub-header, felt zones, value history, "up to ~", current value }.
	 */
	public String[] quakeTexts(Quakes.Quake q) {
		String town = city != null ? city.name : "";
		String where = Quakes.vrancea(q) ? "Vrancea" : place(q.region, unitF);
		double br = Double.NaN;
		if (city != null) {
			double f1 = Math.toRadians(city.lat), f2 = Math.toRadians(q.lat), dl = Math.toRadians(q.lon - city.lon);
			br = (Math.toDegrees(Math.atan2(Math.sin(dl) * Math.cos(f2), Math.cos(f1) * Math.sin(f2) - Math.sin(f1) * Math.cos(f2) * Math.cos(dl))) + 360) % 360;
		}
		String src = q.src;
		String when = dateTime(q.time);
		String mt = q.magType == null || q.magType.length() == 0 ? "M" : q.magType.substring(0, 1).toUpperCase() + q.magType.substring(1).toLowerCase();
		String kind = q.depth < 70 ? Tr.t("shallow earthquake", "cutremur de suprafață") : q.depth < 300 ? Tr.t("intermediate-depth earthquake", "cutremur intermediar")
				: Tr.t("deep earthquake", "cutremur adânc");
		String felt = q.felt >= 2 ? roman(q.felt) : "–";
		String feltHead = (Tr.t("In ", "În ")) + town + (q.felt >= 2 ? Tr.t(": probably felt", ": probabil resimțit") : Tr.t(": probably not felt", ": probabil nu s-a simțit"));
		String feltText = (q.felt >= 2 ? feltCap((int) Math.round(q.felt)) + ". " : "") + Tr.t("Estimated from the magnitude and the distance.", "Estimare din magnitudine și distanță.");
		String source = Tr.t("Source: ", "Sursă: ") + src
				+ (q.changedAt > 0 ? Tr.t(" · revised ", " · revizuit ") + qhm(q.changedAt) : q.updated > 0 ? Tr.t(" · updated ", " · actualizat ") + qhm(q.updated) : "");
		String first = !Double.isNaN(q.firstMag)
				? Tr.t("First: ", "Prima: ") + dec(q.firstMag) + " (" + q.firstSrc + ", " + qhm(q.firstAt) + ") · " + Tr.t("updates by itself", "se actualizează singur")
				: Tr.t("Updates by itself when the seismologists revise it.", "Se actualizează singur când seismologii revizuiesc valoarea.");
		return new String[] { Tr.t("Earthquake in ", "Cutremur în ") + where, when + " · " + Tr.t("depth ", "adâncime ") + dist(q.depth), dec(q.mag), mt,
				dist(q.dist), Tr.t("from ", "de ") + town + (Double.isNaN(br) ? "" : " (" + dir8(br) + ")"), dist(q.depth), kind, felt, feltHead, feltText,
				source, q.official ? Tr.t("official", "oficial") : "", first,
				Tr.t("Did the Android alert show another value?", "Alerta Android a arătat altă valoare?"),
				Tr.t("That is a quick estimate made within seconds from the phones' sensors; for deep earthquakes, like those of Vrancea, it often comes out higher. The value here comes from seismologists.",
						"Aceea e o estimare rapidă, făcută în câteva secunde din senzorii telefoanelor; la cutremurele adânci, ca cele din Vrancea, iese de obicei mai mare. Valoarea de aici vine de la seismologi."),
				Tr.t("Epicentre", "Epicentru") + (Quakes.vrancea(q) ? " · Vrancea" : ""), Tr.t("Big map", "Hartă mare"),
				"M" + dec(q.mag) + " · " + where + " · " + qhm(q.time), dist(q.dist) + " " + Tr.t("from ", "de ") + town + " · " + Tr.t("depth ", "adâncime ") + dist(q.depth),
				Tr.t("Estimated felt zones", "Intensitatea estimată pe zone"), Tr.t("Value history", "Istoricul valorii"), Tr.t("up to ~", "până la ~"),
				qhm(q.changedAt > 0 ? q.changedAt : q.firstAt > 0 ? q.firstAt : q.time) + " · " + src };
	}

	/** The earthquake shown first in the row, or null (the strongest of the last 24 h in the country). */

	/** How many boxes the row of warnings has (the earthquake counts). */
	public int alertCount() {
		return loadCount() + warnGroups().size() + quakeBoxes().size();
	}

	/** The box of the row at X Y (canvas units), -1 when none. */
	public int alertAt(float x, float y) {
		if (alerts.area[2] <= 0 || y < alerts.area[1] || y > alerts.area[1] + alerts.area[3]) return -1;
		if (x < alerts.area[0] || x > alerts.area[0] + alerts.area[2]) return -1;
		float rel = x - alerts.area[0] + alerts.scroll;
		int k = (int) Math.floor(rel / alertStep);
		return k >= 0 && k < alertCount() ? k : -1;
	}

	/** Where box K of the row is on the canvas (x, y, w, h). */
	public float[] alertRect(int k) {
		return new float[] { alerts.area[0] + k * alertStep - alerts.scroll, alerts.area[1], alertStep - 16, alerts.area[3] };
	}

	private float alertStep = 1;

	// Title bars: light pastels with black text, or dark shades with white text (yellow, orange, red).
	private static final int[] BAR_LIGHT = { 0xFFEDF9A5, 0xFFFFC285, 0xFFFF8585 }, BAR_DARK = { 0xFF8C7A12, 0xFFA8561E, 0xFF9E2B2B };
	private static final int QUAKE_LIGHT = 0xFFD9D9D9, QUAKE_DARK = 0xFF5A5954;

	/**
	 * The warnings as ONE row of boxes across WD (Viorel 2026-11-02): the earthquake first (when
	 * there is one), then one box per warning code, red first. COLS fit (a phone: two, a tablet:
	 * three); with more, the row moves on by itself every 2 s (WeatherView) and follows the finger.
	 * F times larger. Returns the bottom of what was drawn, 0 without boxes.
	 */
	private float drawWarnBoxes(float x0, float y, float wd, int cols, float f) {
		return drawWarnBoxes(x0, y, wd, cols, f, false);
	}

	/** v2.242: COMPACT (portrait, mockup 3): two lines, the code and the period on the first; one box as wide as its text. */
	private boolean compact;
	private int compactIdx;
	private boolean tight;

	private float drawWarnBoxes(float x0, float y, float wd, int cols, float f, boolean compactBoxes) {
		compact = compactBoxes;
		List<WarnGroup> gs = warnGroups();
		List<Quakes.Quake> qs = quakeBoxes();
		int nq = qs.size(), nl = loadCount();
		int n = nl + gs.size() + nq, vis = Math.min(cols, n);
		warnBoxes = n;
		alerts.area[2] = 0;
		if (n == 0) return 0;
		// v2.100 (Viorel): landscape: one box takes half the row, not all of it.
		int across = cols > 2 || cw > ch0 ? cols : vis;
		float gap = 16, bw = (wd - gap * (across - 1)) / across, h = (compact ? 104 : 130) * f, step = bw + gap;
		if (compact && n == 1) bw = Math.min(wd, compactNeed(gs, qs, f));
		if (compact && n == 1) {
			step = bw + gap;
			alertStep = step;
		}
		// v2.242: the period on the code's line only when it fits there; else on a third line (all boxes alike).
		tight = false;
		if (compact) for (int k = 0; k < n && !tight; k++) {
			String[] t = k < nl ? loadTexts() : compactTexts(gs, qs, k - nl);
			float chipW = g.width(true, 22 * f, t[0]) + 26;
			tight = chipW + 14 + g.width(false, 20 * f, t[1]) > bw - 24 - 16;
		}
		if (tight) h = 140 * f;
		alertStep = step;
		float[] starts = new float[n];
		for (int k = 0; k < n; k++) starts[k] = k * step;
		alerts.set(starts, n * step - gap - wd);
		alerts.area[0] = x0; alerts.area[1] = y; alerts.area[2] = wd; alerts.area[3] = h;
		warnArea[0] = x0; warnArea[1] = y; warnArea[2] = wd; warnArea[3] = h;
		float dl = doorL(x0), dr = doorR(x0 + wd); // the door: the edge of the box or of the screen the row goes through
		g.clip(dl, y - 2, dr - dl, h + 4);
		g.layerBegin(dl, y - 2, dr - dl, h + 4);
		for (int i = 0; i < n; i++) {
			float x = x0 + i * step - alerts.scroll;
			if (x + bw < dl - 4 || x > dr + 4) continue;
			compactIdx = i - nl;
			if (i < nl) drawLoadBox(x, y, bw, h, f);
			else if (i - nl < nq) drawQuakeBox(qs.get(i - nl), x, y, bw, h, f);
			else drawWarnBox(gs.get(i - nl - nq), x, y, bw, h, f);
		}
		fadeH(alerts, dl, y, dr - dl, h);
		g.unclip();
		return y + h;
	}

	/** The frame of a box with its title bar in BAR and TITLE in it; returns the bar's height. */
	private float alertFrame(float x, float y, float bw, float h, float f, int bar, String title) {
		return alertFrame(x, y, bw, h, f, stripe(bar), title, true);
	}

	/** The same with the stripe's colour STRONG given (ANY: just to tell the overloads apart). */
	private float alertFrame(float x, float y, float bw, float h, float f, int strong, String title, boolean any) {
		// v5.00 (Viorel, mockup): a glass card with a coloured stripe at the left and the code as a label.
		float r = 22, hb = 50 * f;
		// The stripe: the card in the strong colour, the glass over it moved 7 units right (no clip: the row is clipped already).
		g.roundRect(x, y, bw, h, r, strong);
		card(x + 7, y, bw - 7, h, r);
		float hp = fit(true, 22 * f, bw - 60, title), tw = g.width(true, hp, title), ph = hp * 1.45f, px = x + 22, py = y + 14 * f;
		int chip = mix(glass(), strong, dark ? 0.32f : 0.24f);
		g.roundRect(px, py, tw + 26, ph, ph / 2, chip);
		// Design audit (2026-11-23): the label at least 4.5:1 on its chip (COD ROȘU was 3.7 in the dark).
		g.text(true, hp, py + (ph - hp * 1.12f) / 2 + 1, px + 13, title, chipInk(strong, chip));
		return hb;
	}

	/** The strong colour of a warning box's stripe for its old title bar BAR. */
	private int stripe(int bar) {
		// Design audit (2026-11-23): the codes' colours and INFORMARE's blue from Theme (one token each).
		for (int i = 0; i < 3; i++) if (bar == BAR_LIGHT[i] || bar == BAR_DARK[i]) return Theme.warnStrong(i + 1);
		if (bar == QUAKE_LIGHT || bar == QUAKE_DARK) return Theme.dim(dark); // v2.220: the theme's grey
		return Theme.INFO;
	}

	/** v2.242: a compact box: the stripe, CHIP (the code) and PER on the first line, LINE2 in bold under them. */
	private void compactBox(float x, float y, float bw, float h, float f, int strong, String chipT, String per, String line2, boolean alarm) {
		float r = 22;
		g.roundRect(x, y, bw, h, r, strong);
		card(x + 7, y, bw - 7, h, r);
		float px = x + 24, py = y + 12 * f, room = bw - 24 - 16;
		float hp = fit(true, 22 * f, tight ? room : room * 0.55f, chipT), tw = g.width(true, hp, chipT), ph = hp * 1.45f;
		int chip = mix(glass(), strong, dark ? 0.32f : 0.24f);
		g.roundRect(px, py, tw + 26, ph, ph / 2, chip);
		g.text(true, hp, py + (ph - hp * 1.12f) / 2 + 1, px + 13, chipT, chipInk(strong, chip));
		float pr = room - tw - 26 - 14;
		if (tight) {
			float pp = fit(false, 24 * f, room, per);
			ltext(false, pp, y + h - 14 * f - pp * 1.1f, px, per, c.dim);
		} else if (pr > 40) {
			float pp = fit(false, 24 * f, pr, per);
			ltext(false, pp, py + ph / 2 - pp * 0.56f, px + tw + 26 + 14, per, c.dim);
		}
		float lx = px, ly = py + ph + 8 * f;
		if (alarm) {
			g.icon("ui/atentie.png", lx, ly, 34 * f, 31 * f, dark ? c.warnR : c.ink);
			lx += 34 * f + 10;
		}
		ltext(true, fit(true, 28 * f, x + bw - 16 - lx, line2), ly, lx, line2, c.ink);
	}

	/** v2.242: the width one compact box needs for its texts. */
	private float compactNeed(List<WarnGroup> gs, List<Quakes.Quake> qs, float f) {
		String[] t = loadText != null ? loadTexts() : compactTexts(gs, qs, 0);
		float hp = 22 * f, chipW = g.width(true, hp, t[0]) + 26;
		float l1 = chipW + 14 + g.width(false, 24 * f, t[1]), l2 = g.width(true, 28 * f, t[2]) + (t[3] != null ? 44 * f : 0);
		return Math.max(l1, l2) + 24 + 24 + 8;
	}

	/** v2.242: box K's code, period, second line and "alarm" (non-null: the warning sign). */
	private String[] compactTexts(List<WarnGroup> gs, List<Quakes.Quake> qs, int k) {
		if (k < qs.size()) {
			Quakes.Quake q = qs.get(k);
			String l2 = "M " + dec(q.mag) + (q.felt >= 2 ? " · " + Tr.t("Felt here: ", "Resimțit aici: ") + roman(q.felt) : " · " + dist(q.dist));
			return new String[] { Tr.t("EARTHQUAKE", "CUTREMUR"), T.weekdayTime(q.time, clk12), l2, null };
		}
		WarnGroup gr = gs.get(k - qs.size());
		String per = T.weekdayTime(gr.from, clk12) + " – " + T.weekdayTime(gr.until, clk12);
		if (gr.own) return new String[] { Tr.t("INFORMATION", "INFORMARE"), per, ownName(gr.types), null };
		String name = T.warn[gr.level - 1];
		String title = gr.nws ? Nws.levelUp(gr.level) : T.en ? name + " " + T.warnCode : T.warnCode + " " + name;
		return new String[] { title, per, gr.nws ? gr.types.toUpperCase() : T.warnType(gr.types), gr.level >= 3 ? "!" : null };
	}

	/** v2.313: the download box's chip, first line, second line. */
	private String[] loadTexts() {
		String word = Tr.t("Downloading", "Descărcare");
		// The chip already says the word: the second line keeps only the percentage (or why it waits).
		String v = loadText.startsWith(word + " ") ? loadText.substring(word.length() + 1) : loadText;
		return new String[] { word.toUpperCase(), loadTown, v, null };
	}

	private void drawLoadBox(float x, float y, float bw, float h, float f) {
		String[] t = loadTexts();
		if (compact) {
			compactBox(x, y, bw, h, f, Theme.INFO, t[0], t[1], t[2], false);
			return;
		}
		float hb = alertFrame(x, y, bw, h, f, Theme.infoTint(dark), t[0]);
		float room = bw - 30;
		ltext(true, fit(true, 30 * f, room, t[2]), y + hb + 12 * f, x + 24, t[2], c.ink);
		ltext(false, fit(false, 26 * f, room, t[1]), y + hb + 50 * f, x + 24, t[1], c.dim);
	}

	private void drawWarnBox(WarnGroup gr, float x, float y, float bw, float h, float f) {
		if (compact) {
			List<WarnGroup> gs = warnGroups();
			List<Quakes.Quake> qs = quakeBoxes();
			String[] t = compactTexts(gs, qs, compactIdx);
			compactBox(x, y, bw, h, f, gr.own ? stripe(Theme.infoTint(dark)) : stripe((dark ? BAR_DARK : BAR_LIGHT)[gr.level - 1]), t[0], t[1], t[2], t[3] != null);
			return;
		}
		if (gr.own) {
			float hb = alertFrame(x, y, bw, h, f, Theme.infoTint(dark), Tr.t("INFORMATION", "INFORMARE"));
			float room = bw - 30;
			String txt = ownName(gr.types), per = T.weekdayTime(gr.from, clk12) + " – " + T.weekdayTime(gr.until, clk12);
			ltext(true, fit(true, 30 * f, room, txt), y + hb + 12 * f, x + 24, txt, c.ink);
			ltext(false, fit(false, 26 * f, room, per), y + hb + 50 * f, x + 24, per, c.dim);
			return;
		}
		String name = T.warn[gr.level - 1];
		String title = gr.nws ? Nws.levelUp(gr.level) : T.en ? name + " " + T.warnCode : T.warnCode + " " + name;
		float hb = alertFrame(x, y, bw, h, f, (dark ? BAR_DARK : BAR_LIGHT)[gr.level - 1], title);
		float lx = x + 24;
		if (gr.level >= 3) {
			g.icon("ui/atentie.png", x + 14, y + hb + (h - hb - 46 * f) / 2, 50 * f, 46 * f, dark ? c.warnR : c.ink);
			lx = x + 28 + 50 * f;
		}
		float room = x + bw - 12 - lx;
		String txt = gr.nws ? gr.types.toUpperCase() : T.warnType(gr.types);
		String per = T.weekdayTime(gr.from, clk12) + " – " + T.weekdayTime(gr.until, clk12);
		ltext(true, fit(true, 30 * f, room, txt), y + hb + 12 * f, lx, txt, c.ink);
		ltext(false, fit(false, 26 * f, room, per), y + hb + 50 * f, lx, per, c.dim);
	}

	/** "4,2" (Romanian) or "4.2". */
	private String dec(double v) {
		String s = String.format(java.util.Locale.US, "%.1f", v);
		return s.replace('.', Tr.dot());
	}

	private void drawQuakeBox(Quakes.Quake q, float x, float y, float bw, float h, float f) {
		// v2.046 (Viorel): the stripe in the colour of the map's zone the town is in; v2.047: brown outside zone III.
		int fl = (int) Math.round(q.felt);
		int strong = fl >= 3 ? levelColor(fl) : Theme.dim(dark); // v2.220
		if (compact) {
			List<Quakes.Quake> qs = quakeBoxes();
			String[] t = compactTexts(warnGroups(), qs, compactIdx);
			compactBox(x, y, bw, h, f, strong, t[0], t[1], t[2], false);
			return;
		}
		float hb = alertFrame(x, y, bw, h, f, strong, Tr.t("EARTHQUAKE", "CUTREMUR"), true);
		float lx = x + 24, room = bw - 36;
		String l1 = "M " + dec(q.mag) + " · " + T.weekdayTime(q.time, clk12);
		String l2 = q.felt >= 2 ? (Tr.t("Felt here: ", "Resimțit aici: ")) + roman(q.felt) + (Tr.t(" (estimate)", " (estimat)"))
				: (Tr.t("depth ", "adânc. ")) + dist(q.depth) + " · " + dist(q.dist);
		ltext(true, fit(true, 30 * f, room, l1), y + hb + 12 * f, lx, l1, c.ink);
		ltext(false, fit(false, 26 * f, room, l2), y + hb + 50 * f, lx, l2, c.dim);
	}

	/** A distance of KM kilometres: "12 km", or "7 mi" in imperial units (v2.30). */
	public String dist(double km) {
		return unitF ? Math.round(km * 0.621371) + " mi" : Math.round(km) + " km";
	}

	private static final String[] ROMAN = { "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII" };

	public static String roman(double i) {
		int k = (int) Math.round(Math.max(1, Math.min(12, i)));
		return ROMAN[k - 1];
	}

	/** EMS-98 in a few words, for intensity I. */
	public String feltWords(double i) {
		int k = (int) Math.round(Math.max(1, Math.min(12, i)));
		String[] ro = { "nu se simte", "abia simțit, doar de câțiva oameni aflați în repaus", "slab, simțit de puțini oameni, în interior",
				"simțit de mulți oameni în interior; geamurile și ușile vibrează", "puternic, simțit de aproape toți; obiectele se mișcă, unii se sperie",
				"ușoare avarii (fisuri în tencuială); mulți ies afară", "avarii la clădiri; greu de stat în picioare", "avarii grave",
				"distrugeri", "distrugeri mari", "distrugeri foarte mari", "distrugere totală" };
		String[] en = { "not felt", "scarcely felt, only by a few people at rest", "weak, felt by a few people indoors",
				"felt by many indoors; windows and doors rattle", "strong, felt by nearly everyone; objects move, some are frightened",
				"slight damage (cracks in plaster); many run outdoors", "damage to buildings; hard to stand", "heavy damage",
				"destruction", "great destruction", "very great destruction", "complete destruction" };
		return T.en ? Tr.t(en[k - 1]) : ro[k - 1];
	}

	private String dateTime(long ms) {
		Calendar k = Zone.now();
		k.setTimeInMillis(ms);
		String hm = Texts.clock(String.format("%02d:%02d", k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE)), clk12);
		String date = unitF ? String.format("%d/%d/%d", k.get(Calendar.MONTH) + 1, k.get(Calendar.DAY_OF_MONTH), k.get(Calendar.YEAR))
				: String.format("%02d.%02d.%d", k.get(Calendar.DAY_OF_MONTH), k.get(Calendar.MONTH) + 1, k.get(Calendar.YEAR));
		return T.weekdayTime(ms, clk12).replace(" " + hm, "") + " " + date + ", " + hm + ":" + String.format("%02d", k.get(Calendar.SECOND));
	}

	/**
	 * A quake's place: EMSC's capitals in title case ("CRETE, GREECE" -> "Crete, Greece"); USGS's
	 * "5 km NE of Prague, Oklahoma" kept, its kilometres in miles when IMPERIAL (v2.30).
	 */
	public static String place(String region, boolean imperial) {
		if (region == null) return "";
		if (!region.equals(region.toUpperCase())) {
			java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+(?:\\.\\d+)?) km (.*)$").matcher(region);
			if (imperial && m.find()) return Math.round(Double.parseDouble(m.group(1)) * 0.621371) + " mi " + m.group(2);
			return region;
		}
		return titleCase(region);
	}

	public static String titleCase(String s) {
		StringBuilder b = new StringBuilder();
		boolean up = true;
		for (char ch : s.toLowerCase().toCharArray()) {
			b.append(up ? Character.toUpperCase(ch) : ch);
			up = !Character.isLetter(ch);
		}
		return b.toString();
	}

	/**
	 * What the bubble of box K says: [0] = { "title", text }, then { "h", section } and { "t", text }
	 * lines (the app shows them in larger letters).
	 */
	public List<String[]> alertInfo(int k) {
		List<String[]> out = new ArrayList<String[]>();
		if (k >= 0 && k < loadCount()) {
			out.add(new String[] { "title", Tr.t("Downloading", "Descărcare") });
			out.add(new String[] { "t", loadTown + ": " + loadText });
			return out;
		}
		k -= loadCount();
		List<Quakes.Quake> qs = quakeBoxes();
		Quakes.Quake q = k >= 0 && k < qs.size() ? qs.get(k) : null;
		boolean en = T.en;
		String town = city != null ? city.name : "";
		if (q != null) {
			out.add(new String[] { "title", (Tr.t("Earthquake M", "Cutremur M")) + dec(q.mag) });
			out.add(new String[] { "t", (Tr.t("Magnitude: ", "Magnitudine: ")) + dec(q.mag) + (q.magType.length() > 0 ? " (" + q.magType.toUpperCase() + ")" : "") });
			out.add(new String[] { "t", (Tr.t("Time: ", "Ora: ")) + dateTime(q.time) });
			out.add(new String[] { "t", (Tr.t("Region: ", "Zona: ")) + place(q.region, unitF) });
			out.add(new String[] { "t", (Tr.t("Depth: ", "Adâncime: ")) + dist(q.depth) });
			out.add(new String[] { "t", (Tr.t("Epicentre: ", "Epicentru: ")) + dec(Math.abs(q.lat)) + "° " + Tr.compass()[q.lat >= 0 ? 0 : 2] + ", "
					+ dec(Math.abs(q.lon)) + "° " + Tr.compass()[q.lon >= 0 ? 1 : 3] + (Tr.t(", ", ", la ")) + dist(q.dist)
					+ (Tr.t(" from ", " de ")) + town });
			out.add(new String[] { "h", Tr.t("In ", "La ") + town });
			if (q.felt >= 2) out.add(new String[] { "t", (Tr.t("Probably felt, intensity ", "Probabil resimțit, intensitate ")) + roman(q.felt) + ": " + feltWords(q.felt) + "." });
			else out.add(new String[] { "t", Tr.t("Probably not felt here.", "Probabil nu s-a simțit aici.") });
			boolean us = city != null && city.us();
			if (us) out.add(new String[] { "t", Tr.t("Estimated from the magnitude and the distance to the focus (an intensity scale like the Modified Mercalli one); for reports from people, see USGS \"Did You Feel It?\".", "Estimare după magnitudine și distanța până la focar (o scară de intensitate ca Mercalli modificată); pentru mărturiile oamenilor, vezi USGS „Did You Feel It?”.") });
			else out.add(new String[] { "t", Tr.t("Estimated from the magnitude and the distance to the focus (EMS-98 scale); EMSC does not publish the felt reports of each town.", "Estimare după magnitudine și distanța până la focar (scara EMS-98); EMSC nu publică mărturiile pentru fiecare localitate.") });
			if (quakes != null && quakes.size() > 1) {
				out.add(new String[] { "h", Tr.t("All in the last 24 h", "Toate în ultimele 24 h") });
				for (Quakes.Quake o : quakes)
					out.add(new String[] { "t", "M" + dec(o.mag) + " · " + T.weekdayTime(o.time, clk12) + " · " + (Tr.t("depth ", "adânc. ")) + dist(o.depth) });
			}
			if (us) out.add(new String[] { "s", Tr.t("Source: USGS (earthquake.usgs.gov), magnitude 2.5 and over within 300 miles, last 24 h.", "Sursa: USGS (earthquake.usgs.gov), magnitudine 2,5 și peste, pe o rază de 300 de mile, ultimele 24 h.") });
			else out.add(new String[] { "s", Tr.t("Source: EMSC (seismicportal.eu), magnitude 3 and over, last 24 h.", "Sursa: EMSC (seismicportal.eu), magnitudine 3 și peste, ultimele 24 h.") });
			return out;
		}
		List<WarnGroup> gs = warnGroups();
		int gi = k - qs.size();
		if (gi < 0 || gi >= gs.size()) return out;
		WarnGroup gr = gs.get(gi);
		if (gr.nws) return nwsInfo(gr, out);
		if (gr.own) return ownInfo(gr, out);
		String name = T.warn[gr.level - 1];
		out.add(new String[] { "title", Tr.ro() ? "Cod " + name.toLowerCase() : Tr.english() ? titleCase(name) + " warning" : Tr.t("Warning") + " · " + titleCase(name) });
		String[] what = en ? new String[] { Tr.t("Potentially dangerous weather (usual for the season, but locally of higher intensity). Be careful outdoors."),
				Tr.t("Dangerous weather of high intensity. Be very careful, keep up with the forecast and follow the authorities' advice."),
				Tr.t("Very dangerous weather of very high intensity. Take protective measures and follow the authorities' instructions.") }
				: new String[] { "Fenomene meteorologice potențial periculoase (obișnuite pentru sezon, dar local mai intense). Fiți atenți dacă sunteți afară.",
						"Fenomene meteorologice periculoase, de intensitate mare. Fiți foarte vigilenți, urmăriți prognoza și sfaturile autorităților.",
						"Fenomene meteorologice foarte periculoase, de intensitate foarte mare. Luați măsuri de protecție și urmați instrucțiunile autorităților." };
		// v4.50 (Viorel): the values of each phenomenon first (gusts, amounts, temperatures), then
		// its interval and advice; what the code means after them.
		long nowMs = now.getTimeInMillis();
		boolean vals = false;
		for (Warnings.Warn wr : warns) {
			if (wr.until <= nowMs || Math.min(3, Math.max(1, wr.level)) != gr.level) continue;
			out.add(new String[] { "h", T.warnType(wr.type) });
			List<String[]> v = warnValues(wr.type, wr.from, wr.until);
			vals |= !v.isEmpty();
			// v4.52 (Viorel): no values yet (the forecast is old or short): say they are coming.
			if (v.isEmpty()) out.add(new String[] { "v", Tr.t("Values: being updated…", "Valori: în curs de actualizare…") });
			out.addAll(v);
			String st = wr.from <= nowMs ? (Tr.t("In force now, until ", "În vigoare acum, până ")) + T.weekdayTime(wr.until, clk12)
					: (Tr.t("From ", "De ")) + T.weekdayTime(wr.from, clk12) + (Tr.t(" until ", " până ")) + T.weekdayTime(wr.until, clk12);
			out.add(new String[] { "t", st });
			String tip = advice(wr.type);
			if (tip.length() > 0) out.add(new String[] { "t", tip });
		}
		out.add(new String[] { "h", Tr.t("What the code means", "Ce înseamnă codul") });
		out.add(new String[] { "t", what[gr.level - 1] });
		out.add(new String[] { "s", en ? Tr.t("Source: MeteoAlarm (the national weather service), for ") + (city != null ? city.label() : "")
				: "Sursa: MeteoAlarm (ANM), pentru " + (city != null ? city.label() : "") });
		if (vals) out.add(new String[] { "s", Tr.t("Values: the Open-Meteo forecast for the warning's interval.", "Valori: prognoza Open-Meteo pentru intervalul avertizării.") });
		return out;
	}

	/**
	 * The bubble of a US (NWS) box: what the level means, then each alert with its period, the
	 * NWS headline, the description (what, where, when, impacts) and what to do, as NWS wrote them.
	 */
	private List<String[]> nwsInfo(WarnGroup gr, List<String[]> out) {
		out.add(new String[] { "title", Nws.levelWord(gr.level) + " · " + (city != null ? city.name : "") });
		String[] what = { Tr.t("Advisory: weather that is a nuisance or can become dangerous if you are not careful.", "Informare: vreme neplăcută, care poate deveni periculoasă dacă nu ești atent."),
				Tr.t("Watch: the conditions are right for dangerous weather. Be ready to act, keep up with the warnings.", "Atenționare: condițiile sunt favorabile unor fenomene periculoase. Fii pregătit să acționezi și urmărește avertizările."),
				Tr.t("Warning: dangerous weather is happening or about to happen. Take action now to protect yourself.", "Avertizare: fenomenul periculos are loc sau e iminent. Acționează acum ca să te protejezi.") };
		out.add(new String[] { "t", what[gr.level - 1] });
		long nowMs = now.getTimeInMillis();
		for (Warnings.Warn wr : warns) {
			if (!wr.nws || wr.until <= nowMs || Math.min(3, Math.max(1, wr.level)) != gr.level) continue;
			out.add(new String[] { "h", Nws.event(wr.type) });
			String st = wr.from <= nowMs ? (Tr.t("In force now, until ", "În vigoare acum, până ")) + T.weekdayTime(wr.until, clk12)
					: (Tr.t("From ", "De ")) + T.weekdayTime(wr.from, clk12) + (Tr.t(" until ", " până ")) + T.weekdayTime(wr.until, clk12);
			out.add(new String[] { "t", st });
			if (wr.headline.length() > 0) out.add(new String[] { "t", wr.headline });
			if (wr.desc.length() > 0) out.add(new String[] { "t", wr.desc });
			if (wr.instr.length() > 0) {
				out.add(new String[] { "h", Tr.t("What to do", "Ce trebuie făcut") });
				out.add(new String[] { "t", wr.instr });
			}
			if (wr.area.length() > 0) out.add(new String[] { "t", Tr.t("Area: ", "Zona: ") + wr.area });
		}
		out.add(new String[] { "s", Tr.t("Source: National Weather Service (weather.gov), for ", "Sursa: National Weather Service (weather.gov), pentru ") + (city != null ? city.label() : "")
				+ ". " + Tr.t("The alert texts are in English, as NWS publishes them.", "Textele avertizărilor sunt în engleză, așa cum le publică NWS.") });
		return out;
	}

	/**
	 * v4.50 (Viorel): what the forecast says for a warning of TYPE between FROM and UNTIL (the
	 * MeteoAlarm feed gives no values): { "V", main value } then { "v", more }; empty when the
	 * forecast does not reach the interval.
	 */
	List<String[]> warnValues(String type, long from, long until) {
		List<String[]> out = new ArrayList<String[]>();
		if (w == null || w.t0 <= 0 || w.longTemp.length == 0) return out;
		int a = Math.max(0, w.hourIndex(Math.max(from, now.getTimeInMillis()))), b = Math.min(w.longTemp.length - 1, w.hourIndex(until - 1));
		if (a > b) return out;
		// v4.51: a value the forecast lacks is left out (it showed as 0 km/h), and a forecast that
		// ends before the warning says up to when the values go.
		double tMax = Double.NaN, tMin = Double.NaN, wind = Double.NaN, gust = Double.NaN, amt = 0, amt1 = 0, snow = 0;
		int fog = 0;
		for (int k = a; k <= b; k++) {
			double t = w.longTemp[k];
			if (!Double.isNaN(t)) { tMax = Double.isNaN(tMax) ? t : Math.max(tMax, t); tMin = Double.isNaN(tMin) ? t : Math.min(tMin, t); }
			if (k < w.longWind.length && !Double.isNaN(w.longWind[k]) && w.longWind[k] > 0) wind = Double.isNaN(wind) ? w.longWind[k] : Math.max(wind, w.longWind[k]);
			if (k < w.longGust.length && !Double.isNaN(w.longGust[k]) && w.longGust[k] > 0) gust = Double.isNaN(gust) ? w.longGust[k] : Math.max(gust, w.longGust[k]);
			amt += w.longAmt[k];
			amt1 = Math.max(amt1, w.longAmt[k]);
			snow += w.longSnow[k];
			if (w.longCode[k] == 45 || w.longCode[k] == 48) fog++;
		}
		String gusts = Tr.t("Gusts up to ", "Rafale de până la ") + kmh(gust), winds = Tr.t("Wind up to ", "Vânt de până la ") + kmh(wind);
		String rain = Tr.t("Precipitation in total: ", "Precipitații în total: ") + mm(amt), hour = Tr.t("Most in one hour: ", "Cel mai mult într-o oră: ") + mm(amt1);
		String hi = Tr.t("Highest: ", "Maxima: ") + deg(tMax), lo = Tr.t("Lowest: ", "Minima: ") + deg(tMin);
		String snows = Tr.t("Snowfall in total: ", "Ninsoare în total: ") + (unitF ? String.format(java.util.Locale.US, "%.1f", snow / 2.54).replace('.', Tr.dot()) + " in" : d1(snow) + " cm");
		if (Double.isNaN(gust)) gusts = null;
		if (Double.isNaN(wind)) winds = null;
		if (Double.isNaN(tMax)) { hi = null; lo = null; }
		List<String> vs = new ArrayList<String>();
		if (type.equals("wind") || type.startsWith("coastal")) { vs.add(gusts); vs.add(winds); }
		else if (type.startsWith("thunderstorm")) { vs.add(gusts); vs.add(rain); vs.add(hour); }
		else if (type.startsWith("rain") || type.startsWith("flood")) { vs.add(rain); vs.add(hour); if (gust >= 50) vs.add(gusts); }
		else if (type.startsWith("snow") || type.startsWith("avalanche")) { vs.add(snow > 0 ? snows : rain); vs.add(lo); if (gust >= 40) vs.add(gusts); }
		else if (type.startsWith("high-temperature")) { vs.add(hi); vs.add(lo); }
		else if (type.startsWith("low-temperature")) { vs.add(lo); vs.add(hi); }
		else if (type.equals("fog")) { vs.add(Tr.t("Hours of fog: ", "Ore cu ceață: ") + fog); vs.add(lo); }
		else if (type.startsWith("forest-fire")) { vs.add(hi); vs.add(gusts); }
		else { vs.add(gusts); vs.add(rain); }
		while (vs.remove(null)) ;
		if (vs.isEmpty()) return out;
		out.add(new String[] { "V", vs.get(0) });
		for (int i = 1; i < vs.size(); i++) out.add(new String[] { "v", vs.get(i) });
		// The forecast ends before the warning: the values are only up to its last hour.
		if (w.hourIndex(until - 1) > w.longTemp.length - 1)
			out.add(new String[] { "v", Tr.t("(forecast up to ", "(prognoză până ") + T.weekdayTime(w.t0 + w.longTemp.length * 3600000L, clk12) + ")" });
		return out;
	}

	/** A short piece of advice for a warning type. */
	private String advice(String type) {
		boolean en = T.en;
		if (type.equals("wind")) return Tr.t("Stay away from trees, poles and scaffolding; secure loose objects.", "Feriți-vă de copaci, stâlpi și schele; fixați obiectele care pot fi luate de vânt.");
		if (type.startsWith("thunderstorm")) return Tr.t("Lightning, downpours, hail and gusts are possible; take shelter indoors.", "Sunt posibile descărcări electrice, averse, grindină și intensificări ale vântului; adăpostiți-vă în clădiri.");
		if (type.startsWith("rain") || type.startsWith("flood")) return Tr.t("Avoid flooded roads and river banks.", "Evitați drumurile inundate și malurile râurilor.");
		if (type.startsWith("snow")) return Tr.t("Slippery roads; drive only if you must, with winter equipment.", "Drumuri alunecoase; circulați doar dacă e necesar, cu echipament de iarnă.");
		if (type.equals("fog")) return Tr.t("Low visibility; drive slowly with the fog lights on.", "Vizibilitate redusă; circulați încet, cu luminile de ceață aprinse.");
		if (type.startsWith("high-temperature")) return Tr.t("Avoid the sun between 11 and 18, drink plenty of water.", "Evitați soarele între orele 11 și 18 și beți multă apă.");
		if (type.startsWith("low-temperature")) return Tr.t("Dress warmly and limit time outdoors.", "Îmbrăcați-vă gros și stați cât mai puțin afară.");
		if (type.startsWith("forest-fire")) return Tr.t("Do not light fires outdoors.", "Nu aprindeți focul în aer liber.");
		return "";
	}

	// --- Precipitation -------------------------------------------------------------------

	private String rainText() {
		boolean snowNow = Weather.snowCode(w.code);
		if (w.wetNow() || w.precip > 0) {
			String word = snowNow ? T.snowW : T.rainW;
			if (w.rainEnd.length() > 0 && !w.hours.isEmpty() && w.rainAt.equals(w.hours.get(0)))
				return word + " " + T.until + " " + Texts.clock(w.rainEnd, clk12);
			return word + " " + T.now;
		}
		String word = w.snowMaj ? T.snow : T.rain, from = w.snowMaj ? T.snowFrom : T.rainFrom;
		if (w.rainAt.length() > 0 && w.rainEnd.length() > 0)
			return word + " " + Texts.clock(w.rainAt, clk12) + "–" + Texts.clock(w.rainEnd, clk12);
		if (w.rainAt.length() > 0) return from + " " + Texts.clock(w.rainAt, clk12);
		return "";
	}

	/** v3.90: where the precipitation box is (a tap explains the chart). */
	public final float[] precipArea = { 0, 0, 0, 0 };

	private void drawPrecipBox(float pl, float pt, float pw, float ph, float phd) {
		precipArea[0] = pl * hs; precipArea[1] = pt * hs; precipArea[2] = pw * hs; precipArea[3] = ph * hs;
		boolean snow = w.snowMaj || ((w.wetNow() || w.precip > 0) && Weather.snowCode(w.code));
		box(pl, pt, pw, ph, phd);
		String ttl = T.precipUp + " · " + T.next12;
		// In a narrow box a short title, so it stays readable.
		if (fit(true, (phd - 4) * 76 / 100, pw - 41, ttl) < 26) ttl = T.precipUp + " · 12 " + (Tr.t("H", "ORE"));
		head(pt, phd, pl + pw / 2, pw - 40, ttl, 0);
		String rt = rainText(), mx = T.max + " " + w.rainMaxP + "%";
		float room = pw - 42 - g.width(false, 29, mx) - 16;
		if (rt.length() > 0) ltext(true, fit(true, 36, room, rt), pt + 63, pl + 22, rt, c.ink);
		else ltext(true, fit(true, 36, room, T.noPrecip), pt + 63, pl + 22, T.noPrecip, c.dim);
		rtext(false, 29, pt + 68, pl + pw - 20, mx, c.dim);
		boolean leg = false;
		for (boolean s : w.snowy) leg |= s;
		if (leg) {
			drawLegend(pl + 20, pt + 104);
			drawChart(pl + 16, pw - 34, pt + 152, ph - 198);
		} else {
			drawChart(pl + 16, pw - 34, pt + 120, ph - 166);
		}
	}

	/** v2.240 (Viorel 2026-11-30): ploaia în culoarea temei, ninsoarea o nuanță din aceeași familie (Theme). */
	private int rainBar() {
		return theme != null ? c.rain : Theme.rainBar(dark);
	}

	private int snowBar() {
		return theme != null ? c.snow : Theme.snowBar(dark);
	}

	/** v2.240: „fără precipitații” e o linie joasă în dim, nu o bară (barele rămân doar pentru ploaie și ninsoare). */
	private int dryLine() {
		return Theme.atLeast(c.dim, c.card, c.ink, 3.0);
	}

	private static final float DRY_H = 4;

	/** Design audit: a chip's label in STRONG's shade, at least 4.5:1 on the chip CHIP. */
	private int chipInk(int strong, int chip) {
		return Theme.atLeast(dark ? mix(strong, Gfx.WHITE, 0.35f) : mix(strong, Gfx.BLACK, 0.45f), chip, dark ? Gfx.WHITE : Gfx.BLACK, 4.5);
	}

	private void drawLegend(float x, float y) {
		int[] cs = { snowBar(), rainBar(), dryLine() };
		String[] ls = { T.legSnow, T.legRain, T.legDry };
		for (int k = 0; k < 3; k++) {
			if (k == 2) g.rect(x, y + 6, 16, DRY_H, cs[k]); // v2.240: liniuță, ca linia joasă din grafic
			else g.rect(x, y, 16, 16, cs[k]);
			ltext(false, 20, y - 2, x + 23, ls[k], c.dim);
			x += 23 + g.width(false, 20, ls[k]) + 22;
		}
	}

	/** v3.91: the boxes of 4 hours on screen (PARTS of them): their areas and which part (0–2) each shows. */
	public final float[][] partArea = new float[3][4];
	public final int[] partIdx = new int[3];
	public int parts;

	/** v3.91: the slot (index into partArea) of the part box at X, Y (canvas units), -1 for none (the whole chart). */
	public int partAt(float x, float y) {
		for (int j = 0; j < parts; j++) {
			float[] a = partArea[j];
			if (x >= a[0] && x <= a[0] + a[2] && y >= a[1] && y <= a[1] + a[3]) return j;
		}
		return -1;
	}

	/** v3.91: "from–to" of part I of the 12 hours (its end is the hour after its last one). */
	public String partRange(int i) {
		String a = w.hours.get(4 * i), last = w.hours.get(4 * i + 3);
		String end = last.length() >= 5 ? String.format(java.util.Locale.US, "%02d", (Integer.parseInt(last.substring(0, 2)) + 1) % 24) + last.substring(2) : last;
		return Texts.clock(a, clk12) + "–" + Texts.clock(end, clk12);
	}

	/** v3.91 (Viorel): the chance and the amount of each hour of part I (-1 = all 12 hours), for the bubble. */
	public String[] partTable(int i) {
		int from = i < 0 ? 0 : 4 * i, to = i < 0 ? Math.min(12, w.probs.length) : from + 4;
		List<String[]> tb = new ArrayList<String[]>();
		for (int k = from; k < to; k++)
			tb.add(new String[] { Texts.clock(w.hours.get(k), clk12), w.probs[k] + "%", k < w.tileAmt.length ? mm(w.tileAmt[k]) : "–" });
		return table(new String[] { Tr.t("Hour", "Ora"), Tr.t("Chance", "Prob."), Tr.t("Amount", "Cant.") }, tb);
	}

	/** v3.90: which of the three parts of 4 hours (0, 1, 2) have rain or snow; none without 12 hours. */
	private int[] wetParts() {
		if (w.probs.length < 12) return new int[0];
		int[] out = new int[3];
		int n = 0;
		for (int i = 0; i < 3; i++)
			for (int k = 4 * i; k < 4 * i + 4; k++)
				if (w.wet[k]) {
					out[n++] = i;
					break;
				}
		return java.util.Arrays.copyOf(out, n);
	}

	/** v3.90: part I (hours 4i..4i+3) of the precipitation chart in a box of its own. */
	private void drawRainPart(float x, float y, float wd, float h, int i) {
		int from = 4 * i, to = from + 4;
		boolean snow = false;
		int mx = 0;
		for (int k = from; k < to; k++) {
			if (w.wet[k] && w.snowy[k]) snow = true;
			mx = Math.max(mx, w.probs[k]);
		}
		box(x, y, wd, h, 44);
		String last = w.hours.get(to - 1);
		String end = last.length() >= 5 ? String.format(java.util.Locale.US, "%02d", (Integer.parseInt(last.substring(0, 2)) + 1) % 24) + last.substring(2) : last;
		// Viorel: the box is called "Rain" or "Snow" (plural in Romanian: Ploi / Ninsori) and its hours.
		String word = snow ? Tr.t("Snow spells", "Ninsori") : Tr.t("Rain spells", "Ploi");
		head(y, 44, x + wd / 2, wd - 20, word.toUpperCase(), 0);
		String hrs = Texts.clock(w.hours.get(from), clk12) + "–" + Texts.clock(end, clk12);
		ctext(true, fit(true, 30, wd - 24, hrs), y + 54, x + wd / 2, hrs, c.ink);
		String m = T.max + " " + mx + "%";
		ctext(false, fit(false, 24, wd - 24, m), y + 92, x + wd / 2, m, c.dim);
		float ct = y + 132, ch = h - 132 - 38, cl = x + 14, cw2 = wd - 28;
		float pitch = cw2 / 4, bw = pitch * 72 / 100;
		float ty = ct + ch - Weather.RAIN_PROBABILITY * ch / 100;
		for (float d = cl; d < cl + cw2; d += 10) g.rect(d, ty, 5, 2, c.dim);
		for (int k = from; k < to; k++) {
			float bh = !w.wet[k] ? DRY_H : Math.max(4, w.probs[k] * ch / 100), bx = cl + (k - from) * pitch + (pitch - bw) / 2;
			g.rect(bx, ct + ch - bh, bw, bh, !w.wet[k] ? dryLine() : w.snowy[k] ? snowBar() : rainBar());
			String hr = w.hours.get(k);
			String lab = clk12 ? Texts.clock(hr, true).replace(":00", "") : hr.length() >= 2 ? hr.substring(0, 2) : hr;
			ctext(false, fit(false, 22, pitch, lab), ct + ch + 8, bx + bw / 2, lab, c.dim);
		}
	}

	/** One bar per hour, height = probability: rain in the theme colour, snow a lighter shade, dry a low line (v2.240). */
	private void drawChart(float cl, float cw, float ct, float ch) {
		int n = w.probs.length;
		if (n == 0) return;
		float pitch = (float) Math.floor(cw / n), bw = pitch * 85 / 100;
		float ty = ct + ch - Weather.RAIN_PROBABILITY * ch / 100;
		for (float x = cl; x < cl + cw; x += 10) g.rect(x, ty, 5, 2, c.dim);
		for (int k = 0; k < n; k++) {
			float bh = !w.wet[k] ? DRY_H : Math.max(4, w.probs[k] * ch / 100);
			int color = !w.wet[k] ? dryLine() : w.snowy[k] ? snowBar() : rainBar();
			float x = cl + k * pitch + (pitch - bw) / 2;
			g.rect(x, ct + ch - bh, bw, bh, color);
			if (k % 3 == 0) ltext(false, 23, ct + ch + 8, x, Texts.clock(w.hours.get(k), clk12), c.dim);
		}
		// "acum" over the chart where the current time falls, and a dotted line down to the bar.
		String first = w.hours.get(0);
		if (first.length() < 2) return;
		int o = (now.get(Calendar.HOUR_OF_DAY) - Integer.parseInt(first.substring(0, 2)) + 24) % 24;
		if (o >= n) return;
		float nx = cl + o * pitch + now.get(Calendar.MINUTE) * pitch / 60;
		g.poly(new float[] { nx - 8, ct - 8, nx + 8, ct - 8, nx, ct + 3 }, c.accent);
		ctext(true, 15, ct - 25, nx, T.nowMark, c.accent);
		float end = ct + ch - (!w.wet[o] ? DRY_H : Math.max(4, w.probs[o] * ch / 100)) - 2;
		for (float y = ct + 6; y < end; y += 10) g.rect(nx - 1, y, 2, Math.min(6, end - y), c.accent);
	}

	// --- Next days ---------------------------------------------------------------------

	/** Tomorrow / the day after: title, icon, big high, gray "/ low", description. */
	private void drawDayCard(float left, float top, int k, String title) {
		drawDayCardW(left, top, 331, 198, k, title);
	}

	/** v5.30: the same box BW wide (H is 198). */
	private void drawDayCardW(float left, float top, float bw, float h, int k, String title) {
		dayHits.add(new float[] { k, left * hs, top * hs, bw * hs, h * hs });
		box(left, top, bw, h, 52);
		head(top, 52, left + bw / 2, bw - 41, title, 0);
		if (k >= w.dayDates.size()) return;
		String[] d = T.describe(w.dayCodes.get(k), true);
		String hi = t(w.dayHi.get(k)) + "°", lo = "/ " + t(w.dayLo.get(k)) + "°";
		float hp = 93, lp, wh, wl;
		while (true) {
			lp = hp / 2;
			wh = g.width(true, hp, hi);
			wl = g.width(false, lp, lo);
			if (84 + wh + 4 + wl <= bw - 20 || hp < 50) break;
			hp = hp * 94 / 100;
		}
		float gx = Math.max(left + 8, left + (bw - 84 - wh - 4 - wl) / 2);
		dayIcon(d[0], gx - 10, top + 67, 92);
		ltext(true, hp, top + 51 + (93 - hp) * 81 / 100, gx + 84, hi, c.ink);
		ltext(false, lp, top + 90 + (47 - lp) * 81 / 100, gx + 84 + wh + 4, lo, c.dim);
		ctext(false, fit(false, 30, bw - 21, d[1]), top + 160, left + bw / 2, d[1], c.ink);
	}

	/**
	 * Portrait: tomorrow and the next four days as boxes of one size, two at a time with no edge
	 * of the next one; the others come in by dragging the row sideways.
	 */
	private void drawDayStrip(float x, float top, float wd) {
		int n = Math.min(5, w.dayDates.size());
		days.area[2] = 0;
		if (n == 0) return;
		float gap = 16, dw = (wd - gap) / 2, step = dw + gap, h = 198;
		float[] starts = new float[n];
		for (int k = 0; k < n; k++) starts[k] = k * step;
		days.set(starts, n * step - gap - wd);
		days.area[0] = x; days.area[1] = top; days.area[2] = wd; days.area[3] = h;
		float dl = doorL(x), dr = doorR(x + wd); // the door: the edge of the box or of the screen the row goes through
		g.clip(dl, top - 2, dr - dl, h + 4);
		g.layerBegin(dl, top - 2, dr - dl, h + 4);
		for (int k = 0; k < n; k++) {
			float bx = x + k * step - days.scroll;
			if (bx + dw < dl - 4 || bx > dr + 4) continue;
			drawDayCard(bx, top, k, k == 0 ? T.day1 : k == 1 ? T.day2 : T.weekdayUp(w.dayDates.get(k), true));
		}
		fadeH(days, dl, top, dr - dl, h);
		g.unclip();
	}

	/** Three more days: weekday and date, icon, high / low, chance of rain. */
	private void drawDayCols(int first, float top) {
		for (int col = 0; col < 3; col++) {
			float x = 40 + col * 231.5f;
			box(x, top, 215, 150, 44);
			int k = first + col;
			if (k >= w.dayDates.size()) continue;
			float cx = x + 107.5f;
			head(top, 44, cx, 190, T.weekdayUp(w.dayDates.get(k), true), 0);
			dayIcon(T.describe(w.dayCodes.get(k), true)[0], cx - 30, top + 46, 60);
			String s = t(w.dayHi.get(k)) + "° / " + t(w.dayLo.get(k)) + "°";
			float p = fit(true, 36, 190, s);
			ctext(true, p, top + 104 + (36 - p) * 6 / 10, cx, s, c.ink);
		}
	}

	// --- Sun, UV, pollen -------------------------------------------------------------------

	private void scale(float x, float y, int n, int filled, float bw) {
		for (int k = 0; k < n; k++) {
			float sx = x + k * (bw + 4);
			g.rect(sx, y, bw, 10, c.ink);
			if (k >= filled) g.rect(sx + 2, y + 2, bw - 4, 6, c.card);
		}
	}

	// --- Info boxes (sun or moon, UV, pollen, ...) -------------------------------------------

	/** The boxes of the info row, in order: the moon after sunset, humidity only while it rains. */
	private List<String> infoBoxes() {
		List<String> l = new ArrayList<String>();
		// A parcel (v2.60): no pollen (Viorel 2026-11-07).
		boolean pc = parcel != null;
		// Sun / moon, the 24-hour precipitation, UV (Viorel 2026-11-07), then a parcel's own boxes.
		l.add(night() ? "moon" : "sun");
		if (farmer) l.add("r24");
		// v3.10 (Viorel): the farmer's new boxes next to Sun; the US ones only there.
		if (farmer) {
			for (String id : FARM_BOXES) l.add(id);
			if (city != null && city.us()) for (String id : US_BOXES) l.add(id);
		}
		l.add("uv");
		if (pc) for (String id : PARCEL_BOXES) l.add(id);
		// No pollen data in the US (Open-Meteo has it from Copernicus, for Europe only; v2.31).
		if (!pc && (city == null || !city.us())) l.add("pollen");
		if (!pc && (w.precip > 0 || w.code >= 51)) l.add("hum");
		l.add("aqi");
		l.add("press");
		if (!pc) l.add("wind");
		l.add("vis");
		if (hasCompass) l.add("compass");
		return l;
	}

	/** After sunset or before sunrise (today's times). */
	private boolean night() {
		try {
			int m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
			int rise = Integer.parseInt(w.sunrise.substring(0, 2)) * 60 + Integer.parseInt(w.sunrise.substring(3, 5));
			int set = Integer.parseInt(w.sunset.substring(0, 2)) * 60 + Integer.parseInt(w.sunset.substring(3, 5));
			return m >= set || m < rise;
		} catch (Exception e) {
			return false;
		}
	}

	/**
	 * The info boxes in a row WD wide, as many as fit (at least 3); the others come in by sliding
	 * the row sideways, box by box (the next one peeks in at the right).
	 */
	private void drawInfoStrip(float x, float top, float wd, float h) {
		drawInfoStrip(infoBoxes(), x, top, wd, h);
	}

	/** v5.30: the boxes IDS as the moving row. */
	private void drawInfoStrip(List<String> ids, float x, float top, float wd, float h) {
		float gap = 16, peek = 30;
		int per = Math.max(3, Math.min(ids.size() - 1, (int) ((wd - peek) / (200 + gap))));
		// The next box shows its edge at the right, so it is clear the row goes on.
		float bw = (wd - peek - gap * per) / per;
		float step = bw + gap;
		float[] starts = new float[ids.size()];
		for (int i = 0; i < ids.size(); i++) starts[i] = i * step;
		info.set(starts, ids.size() * step - gap - wd);
		info.area[0] = x; info.area[1] = top; info.area[2] = wd; info.area[3] = h;
		float tp = 31;
		for (String id : ids) if (!id.equals("r24") && !xbox(id)) tp = fit(true, tp, bw - 16, infoTitle(id));
		float dl = doorL(x), dr = doorR(x + wd); // the door: the edge of the box or of the screen the row goes through
		g.clip(dl, top - 2, dr - dl, h + 4);
		g.layerBegin(dl, top - 2, dr - dl, h + 4);
		int base = infoIds.size();
		infoIds.addAll(ids);
		for (int i = 0; i < ids.size(); i++) {
			float bx = x + i * step - info.scroll;
			if (bx + bw < dl - 4 || bx > dr + 4) continue;
			infoHits.add(new float[] { base + i, bx * hs, top * hs, bw * hs, h * hs });
			drawInfoBox(ids.get(i), bx, top, bw, h, tp);
		}
		fadeH(info, dl, top, dr - dl, h);
		g.unclip();
	}

	/**
	 * Landscape: the info boxes two by two (no wind box: the wind is next to the weather now),
	 * moved up and down by the finger; the next row peeks in at the bottom.
	 */
	private void drawInfoGrid(float x, float top, float wd, float h) {
		List<String> ids = infoBoxes();
		ids.remove("wind");
		float gap = 14, peek = 26, bw = (wd - gap) / 2;
		int rows = (ids.size() + 1) / 2;
		float bh = rows <= 2 ? (h - gap) / 2 : (h - peek - 2 * gap) / 2, step = bh + gap;
		float[] starts = new float[rows];
		for (int r = 0; r < rows; r++) starts[r] = r * step;
		grid.set(starts, rows * step - gap - h);
		grid.area[0] = x; grid.area[1] = top; grid.area[2] = wd; grid.area[3] = h;
		float tp = 31;
		for (String id : ids) if (!id.equals("r24") && !xbox(id)) tp = fit(true, tp, bw - 16, infoTitle(id));
		g.clip(x - 2, top, wd + 4, h);
		g.layerBegin(x - 2, top, wd + 4, h);
		infoIds = new ArrayList<String>(ids);
		for (int i = 0; i < ids.size(); i++) {
			float by = top + (i / 2) * step - grid.scroll;
			if (by + bh < top - 4 || by > top + h + 4) continue;
			infoHits.add(new float[] { i, (x + (i % 2) * (bw + gap)) * hs, by * hs, bw * hs, bh * hs });
			drawInfoBox(ids.get(i), x + (i % 2) * (bw + gap), by, bw, bh, tp);
		}
		fadeV(grid, x, top, wd, h);
		g.unclip();
	}

	private String infoTitle(String id) {
		boolean en = T.en;
		if (id.equals("sun")) return T.sun;
		if (id.equals("moon")) return Tr.t("MOON", "LUNA");
		if (id.equals("uv")) return T.uvT;
		if (id.equals("pollen")) return T.pollen;
		if (id.equals("hum")) return Tr.t("HUMIDITY", "UMIDITATE");
		if (id.equals("aqi")) return Tr.t("AIR QUALITY", "ICA");
		if (id.equals("press")) return Tr.t("PRESSURE", "PRESIUNE");
		if (id.equals("wind")) return Tr.t("WIND", "VÂNT");
		if (id.equals("vis")) return Tr.t("VISIBILITY", "VIZIBILITATE");
		if (id.equals("r24")) return Tr.t("WATER IN THE SOIL", "APA ÎN SOL");
		if (pbox(id)) return boxTitle(id);
		if (xbox(id)) return xTitle(id);
		return Tr.t("COMPASS", "BUSOLĂ");
	}

	private static String hm(long ms) {
		Calendar k = Zone.now();
		k.setTimeInMillis(ms);
		return String.format("%02d:%02d", k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE));
	}

	private void drawInfoBox(String id, float x, float top, float bw, float h, float tp) {
		float cx = x + bw / 2, hd = 46, body = h - hd;
		boolean en = T.en;
		box(x, top, bw, h, hd);
		String ttl = Tr.ro() && infoTitle(id).equals("LUNA") ? "LUNĂ" : infoTitle(id);
		// The long name of the 24-hour box is cut, not shrunk; the bubble has it whole (Viorel, v2.61).
		if (id.equals("r24") && g.width(true, tp, ttl) > bw - 17) {
			while (ttl.length() > 3 && g.width(true, tp, ttl + "…") > bw - 17) ttl = ttl.substring(0, ttl.length() - 1).trim();
			ttl += "…";
		}
		head(top, hd, cx, bw - 16, ttl, tp);
		float top0 = top;
		// The content is laid out for a box 184 high: in a taller one it sits in the middle.
		top += Math.max(0, (h - 184) / 2);
		if (pbox(id) || xbox(id)) {
			drawParcelBox(id, cx, top, bw);
		} else if (id.equals("r24")) {
			// The water held now in the soil's 3–9 cm layer (v2.70, Viorel), and its change in 24 hours.
			double[] sw = soilWater();
			String v = Double.isNaN(sw[0]) ? "–" : mm(sw[0]);
			ctext(true, fit(true, 52, bw - 16, v), top + 62, cx, v, c.ink);
			String sub = Double.isNaN(sw[1]) ? Tr.t("layer 3–9 cm", "stratul 3–9 cm") : soilMm(sw[1]) + Tr.t(" in 24 h", " în 24 h");
			ctext(false, fit(false, 21, bw - 12, sub), top + 128, cx, sub, c.dim);
		} else if (id.equals("sun")) {
			ctext(false, 20, top + 54, cx, T.sunrise, c.ink);
			ctext(true, 29, top + 78, cx, Texts.clock(w.sunrise, clk12), c.ink);
			ctext(false, 20, top + 121, cx, T.sunset, c.ink);
			ctext(true, 29, top + 145, cx, Texts.clock(w.sunset, clk12), c.ink);
		} else if (id.equals("moon")) {
			long ms = now.getTimeInMillis();
			long[] rs = city != null ? Moon.riseSet(ms, city.lat, city.lon) : new long[2];
			float tx = x + (bw - 52) / 2 + 4;
			ctext(false, 20, top + 54, tx, Tr.t("Moonrise", "Răsare"), c.ink);
			ctext(true, 29, top + 78, tx, rs[0] > 0 ? Texts.clock(hm(rs[0]), clk12) : "–", c.ink);
			ctext(false, 20, top + 121, tx, Tr.t("Moonset", "Apune"), c.ink);
			ctext(true, 29, top + 145, tx, rs[1] > 0 ? Texts.clock(hm(rs[1]), clk12) : "–", c.ink);
			float mx = x + bw - 34, my = top + hd + 138 * 0.42f;
			moonPhase(mx, my, 17, Moon.lit(ms), Moon.waxing(ms));
			ctext(false, 19, my + 24, mx, Math.round(Moon.lit(ms) * 100) + "%", c.dim);
		} else if (id.equals("uv")) {
			int uv = w.uv;
			if (uv >= 0) {
				int l = uv <= 2 ? 1 : uv <= 5 ? 2 : uv <= 7 ? 3 : uv <= 10 ? 4 : 5;
				ctext(true, 74, top + 50, cx, Integer.toString(uv), c.ink);
				ctext(false, fit(false, 22, bw - 12, T.uvLv[l - 1]), top + 128, cx, T.uvLv[l - 1], c.ink);
				scale(cx - 60, top + 162, 5, l, 21);
			} else {
				ctext(true, 74, top + 50, cx, "–", c.ink);
				scale(cx - 60, top + 162, 5, 0, 21);
			}
		} else if (id.equals("pollen")) {
			if (pollenLvl > 0) {
				ctext(true, fit(true, 29, bw - 12, T.polLv[pollenLvl - 1]), top + 62, cx, T.polLv[pollenLvl - 1], c.ink);
				String pl = pollenPlant.length() > 0 ? T.plant(pollenPlant) : T.noPollen;
				ctext(false, fit(false, 22, bw - 12, pl), top + 103, cx, pl, c.ink);
			} else {
				ctext(true, 29, top + 62, cx, "–", c.ink);
				ctext(false, 22, top + 103, cx, T.noData2, c.ink);
			}
			scale(cx - 60, top + 162, 4, Math.max(0, pollenLvl), 27);
		} else if (id.equals("hum")) {
			bigValue(cx, top, w.humidity >= 0 ? w.humidity + "%" : "–", Tr.t("relative humidity", "umiditate relativă"), bw);
			scale(cx - 60, top + 162, 5, w.humidity < 0 ? 0 : Math.max(1, (w.humidity + 19) / 20), 21);
		} else if (id.equals("aqi") && city != null && city.us()) {
			// US AQI (EPA): 0–50 good … 301+ hazardous (v2.31).
			String[] lv = { Tr.t("Good", "Bună"), Tr.t("Moderate", "Moderată"), Tr.t("Unhealthy for sensitive groups", "Nesănătoasă pentru sensibili"),
					Tr.t("Unhealthy", "Nesănătoasă"), Tr.t("Very unhealthy", "Foarte nesănătoasă"), Tr.t("Hazardous", "Periculoasă") };
			int l = aqi < 0 ? 0 : aqi <= 50 ? 1 : aqi <= 100 ? 2 : aqi <= 150 ? 3 : aqi <= 200 ? 4 : aqi <= 300 ? 5 : 6;
			bigValue(cx, top, aqi >= 0 ? Integer.toString(aqi) : "–", l > 0 ? lv[l - 1] : T.noData2, bw);
			scale(cx - 60, top + 162, 6, l, 16.67f);
		} else if (id.equals("aqi")) {
			String[] lv = en ? new String[] { Tr.t("Good"), Tr.t("Fair"), Tr.t("Moderate"), Tr.t("Poor"), Tr.t("Very poor"), Tr.t("Extremely poor") }
					: new String[] { "Bună", "Acceptabilă", "Moderată", "Proastă", "Foarte proastă", "Extrem de proastă" };
			int l = aqi < 0 ? 0 : aqi <= 20 ? 1 : aqi <= 40 ? 2 : aqi <= 60 ? 3 : aqi <= 80 ? 4 : aqi <= 100 ? 5 : 6;
			bigValue(cx, top, aqi >= 0 ? Integer.toString(aqi) : "–", l > 0 ? lv[l - 1] : T.noData2, bw);
			scale(cx - 60, top + 162, 6, l, 16.67f);
		} else if (id.equals("press")) {
			drawPressure(cx, top0 + hd, bw, body);
		} else if (id.equals("wind")) {
			drawWindRose(cx, top0 + hd, bw, body);
		} else if (id.equals("vis")) {
			double v = w.visibility;
			String val = Double.isNaN(v) ? "–" : v >= 10000 ? Math.round(v / 1000) + " km" : v >= 1000 ? String.format("%.1f km", v / 1000).replace('.', Tr.dot()) : Math.round(v / 10) * 10 + " m";
			// Imperial (v2.30): miles, tenths below 10.
			if (unitF && !Double.isNaN(v)) {
				double mi = v / 1609.344;
				val = mi >= 10 ? Math.round(mi) + " mi" : String.format(java.util.Locale.US, "%.1f mi", mi).replace('.', Tr.dot());
			}
			int l = Double.isNaN(v) ? 0 : v >= 10000 ? 4 : v >= 4000 ? 3 : v >= 1000 ? 2 : 1;
			String[] lv = en ? new String[] { Tr.t("Poor (fog)"), Tr.t("Moderate"), Tr.t("Good"), Tr.t("Very good") } : new String[] { "Slabă (ceață)", "Moderată", "Bună", "Foarte bună" };
			bigValue(cx, top, val, l > 0 ? lv[l - 1] : T.noData2, bw);
			scale(cx - 60, top + 162, 4, l, 27);
		} else {
			drawCompassBox(cx, top0 + hd, bw, body);
		}
	}

	/** v4.00: the id of box K of the bottom row ("" for none). */
	public String infoId(int k) {
		return k >= 0 && k < infoIds.size() ? infoIds.get(k) : "";
	}

	/** v4.00: the box of the bottom row under X, Y (any mode), -1 for none. */
	public int infoAt(float x, float y) {
		for (float[] b : infoHits)
			if (b.length > 5 && x >= b[1] && x <= b[1] + b[3] && y >= b[2] && y <= b[2] + b[4]) return (int) b[0];
		Strip[] sts = { info, grid };
		for (Strip st : sts) {
			if (st.area[2] <= 0 || x < st.area[0] || x > st.area[0] + st.area[2] || y < st.area[1] || y > st.area[1] + st.area[3]) continue;
			for (float[] b : infoHits)
				if (x >= b[1] && x <= b[1] + b[3] && y >= b[2] && y <= b[2] + b[4]) return (int) b[0];
		}
		return -1;
	}

	/** v4.00: where box K of the bottom row is (x, y, w, h). */
	public float[] infoRect(int k) {
		for (float[] b : infoHits) if ((int) b[0] == k) return new float[] { b[1], b[2], b[3], b[4] };
		return new float[] { cw / 2 - 50, 900, 100, 100 };
	}

	/**
	 * v4.00 (Viorel): the bubble of a box of the bottom row: its value big at the top ("V"), the
	 * explanations under it. The farmer's boxes keep their own (parcelInfo).
	 */
	public List<String[]> boxInfo(int k) {
		List<String[]> out = new java.util.ArrayList<String[]>();
		String id = infoId(k);
		if (w == null || id.length() == 0) return out;
		if (farmInfo(id)) return parcelInfo(k);
		String ttl = infoTitle(id);
		if (Tr.ro() && ttl.equals("LUNA")) ttl = "LUNĂ";
		out.add(new String[] { "title", ttl + " · " + place() });
		if (id.equals("sun")) {
			int len = minutes(w.sunset) - minutes(w.sunrise);
			// v5.22 (Viorel): under the value what it means, the rest below.
			out.add(new String[] { "V", "↑ " + Texts.clock(w.sunrise, clk12) + "   ↓ " + Texts.clock(w.sunset, clk12)
					+ (len > 0 ? MEAN + Tr.t("Day length: ", "Durata zilei: ") + len / 60 + " h " + len % 60 + " min" : "") });
			out.add(new String[] { "t", Tr.t("Sunrise and sunset at the town, local time.", "Răsăritul și apusul soarelui în localitate, ora locală.") });
		} else if (id.equals("moon")) {
			long ms = now.getTimeInMillis();
			long[] rs = city != null ? Moon.riseSet(ms, city.lat, city.lon) : new long[2];
			out.add(new String[] { "V", "↑ " + (rs[0] > 0 ? Texts.clock(hm(rs[0]), clk12) : "–") + "   ↓ " + (rs[1] > 0 ? Texts.clock(hm(rs[1]), clk12) : "–")
					+ MEAN + moonName(Moon.phase(ms)) });
			out.add(new String[] { "v", Tr.t("Lit part of the Moon: ", "Partea luminată a Lunii: ") + Math.round(Moon.lit(ms) * 100) + "%" });
			out.add(new String[] { "t", Tr.t("Moonrise and moonset at the town; the circle shows the lit part of the Moon.", "Răsăritul și apusul Lunii în localitate; cercul arată partea luminată a Lunii.") });
		} else if (id.equals("uv")) {
			int uv = w.uv, l = uv < 0 ? 0 : uv <= 2 ? 1 : uv <= 5 ? 2 : uv <= 7 ? 3 : uv <= 10 ? 4 : 5;
			String adv = l <= 1 ? Tr.t("no protection needed", "nu e nevoie de protecție") : l <= 3 ? Tr.t("sunglasses, hat and sunscreen at midday", "ochelari, pălărie și cremă la prânz")
					: Tr.t("avoid the sun at midday", "evită soarele la prânz");
			out.add(new String[] { "V", uv < 0 ? "–" : uv + MEAN + T.uvLv[l - 1] + " · " + adv });
			out.add(new String[] { "t", Tr.t("UV index: how strong the sun's ultraviolet rays are at noon on a clear sky. 0–2 low, 3–5 moderate, 6–7 high, 8–10 very high, 11+ extreme.",
					"Indicele UV: cât de puternice sunt razele ultraviolete ale soarelui la prânz, pe cer senin. 0–2 scăzut, 3–5 moderat, 6–7 ridicat, 8–10 foarte ridicat, 11+ extrem.") });
			out.add(new String[] { "t", Tr.t("From 3 up: sunglasses, a hat and sunscreen around midday.", "De la 3 în sus: ochelari de soare, pălărie și cremă de protecție în jurul prânzului.") });
		} else if (id.equals("pollen")) {
			out.add(new String[] { "V", (pollenLvl > 0 ? T.polLv[pollenLvl - 1] : "–") + (pollenLvl > 0 && pollenPlant.length() > 0 ? MEAN + T.plant(pollenPlant) : "") });
			out.add(new String[] { "t", Tr.t("Pollen in the air today, for the plant with the most: low, moderate, high or very high.", "Polenul din aer azi, pentru planta cu cel mai mult: scăzut, moderat, ridicat sau foarte ridicat.") });
		} else if (id.equals("hum")) {
			int h = w.humidity;
			out.add(new String[] { "V", h >= 0 ? h + "%" + MEAN + (h < 30 ? Tr.t("Dry air", "Aer uscat") : h <= 60 ? Tr.t("Comfortable", "Confortabil")
					: h <= 90 ? Tr.t("Humid air", "Aer umed") : Tr.t("Very humid · fog or dew likely", "Foarte umed · probabil ceață sau rouă")) : "–" });
			out.add(new String[] { "t", Tr.t("Relative humidity: how much water vapour the air holds compared with the most it could hold at this temperature. Above 90% fog or dew is likely.",
					"Umiditatea relativă: câți vapori de apă are aerul față de cât ar putea ține la această temperatură. Peste 90% sunt probabile ceața sau roua.") });
		} else if (id.equals("aqi")) {
			boolean us = city != null && city.us();
			int q = aqi < 0 ? -1 : us ? (aqi <= 50 ? 0 : aqi <= 100 ? 2 : aqi <= 150 ? 3 : 4) : (aqi <= 20 ? 0 : aqi <= 40 ? 1 : aqi <= 60 ? 2 : aqi <= 80 ? 3 : 4);
			String[] ql = { Tr.t("Good · clean air", "Bun · aer curat"), Tr.t("Fair", "Acceptabil"), Tr.t("Moderate", "Moderat"),
					Tr.t("Poor · sensitive people should limit effort outdoors", "Slab · persoanele sensibile să evite efortul afară"), Tr.t("Very poor · unhealthy air", "Foarte slab · aer nesănătos") };
			out.add(new String[] { "V", aqi >= 0 ? aqi + MEAN + ql[q] : "–" });
			out.add(new String[] { "t", us ? Tr.t("US air quality index (EPA, 0–500): 0–50 good, 51–100 moderate, over 150 unhealthy. Lower is better.",
					"Indicele american al calității aerului (EPA, 0–500): 0–50 bun, 51–100 moderat, peste 150 nesănătos. Mai mic e mai bine.")
					: Tr.t("European air quality index: the worst of fine particles, ozone, nitrogen dioxide and sulphur dioxide. 0–20 good, 20–40 fair, over 60 poor. Lower is better.",
							"Indicele european al calității aerului: cel mai rău dintre particulele fine, ozon, dioxid de azot și dioxid de sulf. 0–20 bun, 20–40 acceptabil, peste 60 slab. Mai mic e mai bine.") });
		} else if (id.equals("press")) {
			double pr = w.pressure;
			String pm = pr < 1000 ? Tr.t("Low pressure · unsettled weather, wind and rain likely", "Presiune joasă · vreme instabilă, posibil vânt și ploaie")
					: pr < 1013 ? Tr.t("Slightly low pressure · changeable weather", "Presiune ușor scăzută · vreme schimbătoare")
					: pr <= 1020 ? Tr.t("Normal pressure", "Presiune normală") : Tr.t("High pressure · settled weather", "Presiune ridicată · vreme stabilă");
			out.add(new String[] { "V", Double.isNaN(pr) ? "–" : (unitF ? String.format(java.util.Locale.US, "%.2f inHg", pr * 0.0295300).replace('.', Tr.dot()) : Math.round(pr) + " hPa") + MEAN + pm });
			out.add(new String[] { "t", Tr.t("Air pressure at sea level: under 1000 hPa low, 1000–1013 slightly low, 1013–1020 normal, over 1020 high.",
					"Presiunea aerului la nivelul mării: sub 1000 hPa joasă, 1000–1013 ușor scăzută, 1013–1020 normală, peste 1020 ridicată.") });
			// v2.240 (Nimbus idea 12.5): a careful biometeo note when the pressure or the temperature changes fast.
			String bio = Outdoor.bio(w);
			if (bio != null) {
				out.add(new String[] { "h", Tr.t("Biometeo (for guidance)", "Biometeo (orientativ)") });
				out.add(new String[] { "t", bio });
			}
		} else if (id.equals("wind")) {
			double ws = w.wind;
			String wm = ws < 2 ? Tr.t("Calm", "Calm") : ws < 12 ? Tr.t("Light wind", "Vânt slab") : ws < 29 ? Tr.t("Moderate wind", "Vânt moderat")
					: ws < 50 ? Tr.t("Strong wind", "Vânt puternic") : ws < 75 ? Tr.t("Very strong wind", "Vânt foarte puternic") : Tr.t("Storm", "Furtună");
			out.add(new String[] { "V", Double.isNaN(ws) ? "–" : kmh(ws) + (Double.isNaN(w.windDir) ? "" : " · " + dir8(w.windDir)) + MEAN + wm });
			out.add(new String[] { "t", Tr.t("Wind speed 10 m above the ground and the direction it blows from (the pointer on the ring).",
					"Viteza vântului la 10 m deasupra solului și direcția din care bate (indicatorul de pe cerc).") });
		} else if (id.equals("vis")) {
			double v = w.visibility;
			String val = Double.isNaN(v) ? "–" : v >= 1000 ? Math.round(v / 100) / 10.0 + " km" : Math.round(v / 10) * 10 + " m";
			if (unitF && !Double.isNaN(v)) val = String.format(java.util.Locale.US, "%.1f mi", v / 1609.344);
			int vl = Double.isNaN(v) ? 0 : v >= 10000 ? 4 : v >= 4000 ? 3 : v >= 1000 ? 2 : 1;
			String[] vlv = T.en ? new String[] { Tr.t("Poor (fog)"), Tr.t("Moderate"), Tr.t("Good"), Tr.t("Very good") } : new String[] { "Slabă (ceață)", "Moderată", "Bună", "Foarte bună" };
			out.add(new String[] { "V", val.replace(".0 ", " ").replace('.', Tr.dot()) + (vl > 0 ? MEAN + vlv[vl - 1] : "") });
			out.add(new String[] { "t", Tr.t("How far one can see: under 1 km poor (fog), 1–4 km moderate, 4–10 km good, over 10 km very good.",
					"Cât de departe se vede: sub 1 km slab (ceață), 1–4 km moderat, 4–10 km bun, peste 10 km foarte bun.") });
		}
		out.add(new String[] { "s", srcOM() });
		return out;
	}

	/** v5.22: in a bubble's big value, what follows this mark is its meaning (a smaller line under it). */
	public static final String MEAN = "\u0001";

	/** v5.22: the Moon's phase (Moon.phase). */
	private static String moonName(int k) {
		switch (k) {
		case 0: return Tr.t("New Moon", "Lună nouă");
		case 1: return Tr.t("Waxing crescent", "Semilună în creștere");
		case 2: return Tr.t("First quarter", "Primul pătrar");
		case 3: return Tr.t("Waxing gibbous", "Lună în creștere");
		case 4: return Tr.t("Full Moon", "Lună plină");
		case 5: return Tr.t("Waning gibbous", "Lună în descreștere");
		case 6: return Tr.t("Last quarter", "Ultimul pătrar");
		default: return Tr.t("Waning crescent", "Semilună în descreștere");
		}
	}

	/** v4.00: the bubble of hour box K outside the farmer mode: the value first, then what it means. */
	public List<String[]> townHourInfo(int k) {
		List<String[]> out = new java.util.ArrayList<String[]>();
		if (w == null || k < 0 || k >= w.tileHours.size()) return out;
		out.add(new String[] { "title", hourTitle(k) + " · " + place() });
		String[] d = T.describe(w.tileCode[k], w.tileDay[k]);
		out.add(new String[] { "V", deg(w.tileTemp[k]) + " · " + d[1] });
		out.add(new String[] { "v", Tr.t("Rain chance: ", "Prob. ploaie: ") + probAt(k) + "% · " + mm(mmAt(k)) });
		out.add(new String[] { "t", Tr.t("The forecast for this hour at the town.", "Prognoza pentru această oră în localitate.") });
		out.add(new String[] { "s", srcOM() });
		return out;
	}

	/** v4.00: the box under X, Y in LIST ({ k, x, y, w, h } each) inside strip ST, -1 for none. */
	private static int hitAt(List<float[]> list, Strip st, float x, float y) {
		if (st.area[2] <= 0 || x < st.area[0] || x > st.area[0] + st.area[2] || y < st.area[1] || y > st.area[1] + st.area[3]) return -1;
		for (float[] b : list) if (x >= b[1] && x <= b[1] + b[3] && y >= b[2] && y <= b[2] + b[4]) return (int) b[0];
		return -1;
	}

	private static float[] hitRect(List<float[]> list, int k) {
		for (float[] b : list) if ((int) b[0] == k) return new float[] { b[1], b[2], b[3], b[4] };
		return null;
	}

	/** v4.00: the hour box (outside the farmer mode) or day box under X, Y: { 0 hour / 1 day, k }; null for none. */
	public int[] boxAt(float x, float y) {
		if (w == null) return null;
		int k = hitAt(hourHits, hours, x, y);
		if (k >= 1) return new int[] { 0, k };
		k = hitAt(dayHits, days, x, y);
		// v5.33 (Viorel): on the glass page (phone and tablet) the Tomorrow and Day after boxes open their bubble too.
		if (k < 0 && neo && (pageS.area[2] <= 0 || y >= pageS.area[1] && x <= pageS.area[0] + pageS.area[2]))
			for (float[] b : dayHits)
				if (b[0] <= 1 && x >= b[1] && x <= b[1] + b[3] && y >= b[2] && y <= b[2] + b[4]) k = (int) b[0];
		return k >= 0 ? new int[] { 1, k } : null;
	}

	public float[] boxRect(int kind, int k) {
		float[] r = hitRect(kind == 0 ? hourHits : dayHits, k);
		return r != null ? r : new float[] { cw / 2 - 50, 900, 100, 100 };
	}

	/** v4.00: the bubble of day box K: the highest and lowest temperature first. */
	public List<String[]> dayInfo(int k) {
		List<String[]> out = new java.util.ArrayList<String[]>();
		if (w == null || k < 0 || k >= w.dayDates.size()) return out;
		String title = k == 0 ? T.day1 : k == 1 ? T.day2 : T.weekdayUp(w.dayDates.get(k), true);
		out.add(new String[] { "title", title + " · " + place() });
		out.add(new String[] { "V", t(w.dayHi.get(k)) + "° / " + t(w.dayLo.get(k)) + "°" });
		out.add(new String[] { "v", T.describe(w.dayCodes.get(k), true)[1] + " · " + T.pop + " " + w.dayPop.get(k) + "%" });
		out.add(new String[] { "t", Tr.t("The forecast for the day at the town: the highest and the lowest temperature, the weather and the chance of rain.",
				"Prognoza zilei în localitate: temperatura cea mai mare și cea mai mică, vremea și probabilitatea de ploaie.") });
		out.add(new String[] { "s", srcOM() });
		return out;
	}

	private static int minutes(String hhmm) {
		try {
			return Integer.parseInt(hhmm.substring(0, 2)) * 60 + Integer.parseInt(hhmm.substring(3, 5));
		} catch (Exception e) {
			return 0;
		}
	}

	/** A big value under the title and a short text under it. */
	private void bigValue(float cx, float top, String val, String sub, float bw) {
		float p = fit(true, 58, bw - 20, val);
		ctext(true, p, top + 58 + (58 - p) / 2, cx, val, c.ink);
		ctext(false, fit(false, 22, bw - 12, sub), top + 128, cx, sub, c.ink);
	}

	/** The Moon at CX CY, radius R: the lit part filled (on the right while it grows). */
	private void moonPhase(float cx, float cy, float r, double lit, boolean waxing) {
		g.arc(cx, cy, r, 0, 360, 2, c.ink);
		int n = 24;
		float sgn = waxing ? 1 : -1;
		float[] p = new float[(2 * n + 2) * 2];
		int k = 0;
		for (int i = 0; i <= n; i++) {
			double a = Math.PI * (-0.5 + (double) i / n);
			p[k++] = cx + sgn * r * (float) Math.cos(a);
			p[k++] = cy + r * (float) Math.sin(a);
		}
		for (int i = n; i >= 0; i--) {
			double a = Math.PI * (-0.5 + (double) i / n);
			p[k++] = cx + sgn * r * (float) (Math.cos(a) * (1 - 2 * lit));
			p[k++] = cy + r * (float) Math.sin(a);
		}
		g.poly(p, c.ink);
	}

	/** A thin line from (x1, y1) to (x2, y2). */
	private void line(float x1, float y1, float x2, float y2, float wdt, int col) {
		float dx = x2 - x1, dy = y2 - y1, l = (float) Math.sqrt(dx * dx + dy * dy);
		if (l == 0) return;
		float nx = -dy / l * wdt / 2, ny = dx / l * wdt / 2;
		g.poly(new float[] { x1 + nx, y1 + ny, x2 + nx, y2 + ny, x2 - nx, y2 - ny, x1 - nx, y1 - ny }, col);
	}

	/** Pressure as an arc from 960 to 1060 hPa (gap at the bottom), the value and the trend inside. */
	private void drawPressure(float cx, float top, float bw, float body) {
		boolean en = T.en;
		float r = Math.min(bw * 0.36f, body * 0.40f), cy = top + body * 0.50f;
		int track = mix(c.page, c.ink, dark ? 0.25f : 0.15f); // v2.220: the theme's grey
		g.arc(cx, cy, r, 135, 270, 9, track);
		for (int i = 0; i <= 20; i++) {
			double a = Math.toRadians(135 + 270.0 * i / 20);
			float l = i % 5 == 0 ? 9 : 5;
			line(cx + (float) Math.cos(a) * (r - 8), cy + (float) Math.sin(a) * (r - 8), cx + (float) Math.cos(a) * (r - 8 - l),
					cy + (float) Math.sin(a) * (r - 8 - l), i % 5 == 0 ? 2 : 1, c.dim);
		}
		double p = w.pressure;
		if (Double.isNaN(p)) {
			ctext(true, 34, cy - 20, cx, "–", c.ink);
			return;
		}
		float f = (float) Math.max(0, Math.min(1, (p - 960) / 100));
		g.arc(cx, cy, r, 135, Math.max(2, 270 * f), 9, c.ink);
		// Imperial (v2.30): inches of mercury, as the US weather service gives it.
		String val = unitF ? String.format(java.util.Locale.US, "%.2f", p * 0.0295300).replace('.', Tr.dot()) : Long.toString(Math.round(p));
		ctext(true, fit(true, 34, r * 1.5f, val), cy - 26, cx, val, c.ink);
		ctext(false, 18, cy + 10, cx, unitF ? "inHg" : "hPa", c.ink);
		double t = w.pressTrend;
		String tr = Double.isNaN(t) ? "" : Math.abs(t) < 1 ? (Tr.t("steady", "stabilă")) : t <= -3 ? (Tr.t("↓ falling fast", "↓ scade rapid"))
				: t < 0 ? (Tr.t("↓ falling", "↓ scade")) : t >= 3 ? (Tr.t("↑ rising fast", "↑ crește rapid")) : (Tr.t("↑ rising", "↑ crește"));
		if (tr.length() > 0) ctext(false, fit(false, 18, bw - 16, tr), top + body - 28, cx, tr, c.dim);
	}

	/** A compass ring with the cardinal letters, turned by ROT degrees (north at the top for 0). */
	private void rose(float cx, float cy, float r, float rot, boolean accentN) {
		g.arc(cx, cy, r, 0, 360, 2, c.ink);
		for (int i = 0; i < 16; i++) {
			if (i % 4 == 0) continue;
			double a = Math.toRadians(i * 22.5 - rot - 90);
			line(cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r, cx + (float) Math.cos(a) * (r - (i % 2 == 0 ? 7 : 4)),
					cy + (float) Math.sin(a) * (r - (i % 2 == 0 ? 7 : 4)), 1.5f, c.dim);
		}
		String[] L = Tr.compass();
		for (int i = 0; i < 4; i++) {
			double a = Math.toRadians(i * 90 - rot - 90);
			float lx = cx + (float) Math.cos(a) * (r - 13), ly = cy + (float) Math.sin(a) * (r - 13);
			ctext(true, 16, ly - 9, lx, L[i], i == 0 && accentN ? c.accent : c.ink);
		}
	}

	/** Wind: the ring (north up), a pointer on the ring where the wind comes from, the speed inside. */
	private void drawWindRose(float cx, float top, float bw, float body) {
		float r = Math.min(bw * 0.38f, body * 0.44f), cy = top + body * 0.5f;
		rose(cx, cy, r, 0, true);
		if (Double.isNaN(w.wind)) {
			ctext(true, 30, cy - 18, cx, "–", c.ink);
			return;
		}
		String sp = unitF ? Long.toString(Math.round(w.wind * 0.621371)) : Long.toString(Math.round(w.wind));
		ctext(true, 30, cy - 26, cx, sp, c.ink);
		ctext(false, 16, cy + 6, cx, unitF ? "mph" : "km/h", c.ink);
		if (!Double.isNaN(w.windDir)) {
			double a = Math.toRadians(w.windDir - 90);
			float ca = (float) Math.cos(a), sa = (float) Math.sin(a), tipR = r - 4, baseR = r + 9, hw = 8;
			g.poly(new float[] { cx + ca * tipR, cy + sa * tipR, cx + ca * baseR - sa * hw, cy + sa * baseR + ca * hw,
					cx + ca * baseR + sa * hw, cy + sa * baseR - ca * hw }, c.ink);
		}
	}

	/** Compass: the ring turns with the phone; the mark on top is where the phone points. */
	private void drawCompassBox(float cx, float top, float bw, float body) {
		boolean en = T.en, has = !Float.isNaN(heading);
		float r = Math.min(bw * 0.38f, body * 0.42f), cy = top + body * 0.53f;
		rose(cx, cy, r, has ? heading : 0, has);
		g.poly(new float[] { cx, cy - r + 6, cx - 7, cy - r - 8, cx + 7, cy - r - 8 }, has ? c.accent : c.dim);
		if (!has) {
			ctext(false, fit(false, 17, r * 1.1f, Tr.t("no compass", "fără busolă")), cy - 10, cx, Tr.t("no compass", "fără busolă"), c.dim);
			return;
		}
		int deg = Math.round(((heading % 360) + 360) % 360) % 360;
		String dir = Tr.dirs8()[(int) Math.round(deg / 45.0) % 8];
		ctext(true, 26, cy - 24, cx, dir, c.ink);
		ctext(false, 18, cy + 4, cx, deg + "°", c.ink);
	}

	private void drawSunBox(float x, float top, float w3, float h) {
		box(x, top, w3, h, 46);
		float c1 = x + w3 / 6, c2 = x + w3 / 2, c3 = x + w3 * 5 / 6;
		float p = 31;
		float hw = Math.min(200, w3 / 3 - 16);
		for (String s : new String[] { T.sun, T.uvT, T.pollen }) p = fit(true, p, hw, s);
		head(top, 46, c1, hw, T.sun, p);
		head(top, 46, c2, hw, T.uvT, p);
		head(top, 46, c3, hw, T.pollen, p);
		for (float dx : new float[] { x + w3 / 3, x + w3 * 2 / 3 }) g.rect(dx - 1, top + 60, 2, h - 76, rule());
		ctext(false, 20, top + 54, c1, T.sunrise, c.ink);
		ctext(true, 29, top + 78, c1, Texts.clock(this.w.sunrise, clk12), c.ink);
		ctext(false, 20, top + 121, c1, T.sunset, c.ink);
		ctext(true, 29, top + 145, c1, Texts.clock(this.w.sunset, clk12), c.ink);
		int uv = this.w.uv;
		if (uv >= 0) {
			int l = uv <= 2 ? 1 : uv <= 5 ? 2 : uv <= 7 ? 3 : uv <= 10 ? 4 : 5;
			ctext(true, 74, top + 50, c2, Integer.toString(uv), c.ink);
			ctext(false, 22, top + 128, c2, T.uvLv[l - 1], c.ink);
			scale(c2 - 60, top + 162, 5, l, 21);
		} else {
			ctext(true, 74, top + 50, c2, "–", c.ink);
			scale(c2 - 60, top + 162, 5, 0, 21);
		}
		if (pollenLvl > 0) {
			ctext(true, 29, top + 62, c3, T.polLv[pollenLvl - 1], c.ink);
			ctext(false, 22, top + 103, c3, pollenPlant.length() > 0 ? T.plant(pollenPlant) : T.noPollen, c.ink);
		} else {
			ctext(true, 29, top + 62, c3, "–", c.ink);
			ctext(false, 22, top + 103, c3, T.noData2, c.ink);
		}
		scale(c3 - 60, top + 162, 4, Math.max(0, pollenLvl), 27);
	}

	// --- Wind and compass --------------------------------------------------------------------

	/**
	 * The phone's heading (degrees from north, the way the top of the screen points when the phone
	 * lies flat, or the way its back faces when it stands), from the compass; NaN without one.
	 */
	public float heading = Float.NaN;


	/**
	 * "WIND NE 9 KM/H" right-aligned at RIGHT, and before it a small compass: a ring with the north
	 * mark and an arrow the way the wind blows, both turned with the phone (north up without a compass).
	 */
	private float windRing = 0.62f;

	private void windLine(float px, float top, float right) {
		if (Double.isNaN(w.wind)) return;
		String speed = unitF ? Math.round(w.wind * 0.621371) + " mph" : Math.round(w.wind) + " km/h";
		boolean dir = !Double.isNaN(w.windDir);
		String from = dir ? Tr.dirs8()[(int) Math.round(((w.windDir % 360) + 360) % 360 / 45) % 8] + " " : "";
		String txt = T.wind + " " + from + speed; // v5.00: as written, grey (the mockup)
		float x = rtext(false, px, top, right, txt, c.dim);
		if (!dir || Math.round(w.wind) == 0) return;
		float r = px * windRing, cx = x - r - 12, cy = top + px * 0.52f;
		float turn = Float.isNaN(heading) ? 0 : heading;
		g.arc(cx, cy, r, 0, 360, 2, c.ink);
		// North: a small triangle on the ring.
		double na = Math.toRadians(-turn - 90);
		float nx = cx + (float) Math.cos(na) * r * 0.8f, ny = cy + (float) Math.sin(na) * r * 0.8f;
		float tx = (float) Math.cos(na + Math.PI / 2) * r * 0.3f, ty = (float) Math.sin(na + Math.PI / 2) * r * 0.3f;
		g.poly(new float[] { nx + (float) Math.cos(na) * r * 0.42f, ny + (float) Math.sin(na) * r * 0.42f, nx + tx, ny + ty, nx - tx, ny - ty },
				Float.isNaN(heading) ? c.dim : c.accent);
		// The wind blows toward windDir + 180.
		double a = Math.toRadians(w.windDir + 180 - turn - 90), ca = Math.cos(a), sa = Math.sin(a);
		float L = r * 0.78f, hw = r * 0.42f;
		float hx = cx + (float) ca * L, hy = cy + (float) sa * L, bx = cx - (float) ca * L * 0.55f, by = cy - (float) sa * L * 0.55f;
		float nxp = (float) -sa, nyp = (float) ca;
		g.poly(new float[] { hx, hy, bx + nxp * hw, by + nyp * hw, cx - (float) ca * L * 0.2f, cy - (float) sa * L * 0.2f, bx - nxp * hw, by - nyp * hw }, c.ink);
	}

	// --- Night clock ----------------------------------------------------------------------------

	/** Night clock (charging at night): the screen dark, a big dim clock, the weather in one line. */
	public boolean nightClock;

	private void drawNightClock(float ch) {
		int bg = 0xFF000000, ink = 0xFF8C8A84, dimInk = 0xFF5E5C58;
		g.rect(0, 0, cw, ch, bg);
		int h = now.get(Calendar.HOUR_OF_DAY), m = now.get(Calendar.MINUTE);
		String hm;
		if (clk12) hm = (h % 12 == 0 ? 12 : h % 12) + String.format(":%02d", m);
		else hm = String.format("%02d:%02d", h, m);
		boolean land = cw > ch;
		float px = fit(true, land ? ch * 0.55f : cw * 0.42f, cw - 120, hm);
		float cy = ch * (land ? 0.42f : 0.40f);
		ctext(true, px, cy - px * 0.56f, cw / 2, hm, ink);
		if (clk12) ctext(true, px * 0.2f, cy - px * 0.56f + px * 1.02f, cw / 2, h < 12 ? "AM" : "PM", dimInk);
		float y = cy + px * 0.62f + (clk12 ? px * 0.22f : 0);
		ctext(false, fit(false, 36, cw - 120, T.date(now)), y, cw / 2, T.date(now), ink);
		if (w != null) {
			String[] d = T.describe(w.code, w.isDay);
			String line = t(w.temp) + "°  " + d[1] + (city != null ? "  ·  " + place() : "");
			float lp = fit(false, 32, cw - 220, line), lw = g.width(false, lp, line), ic = lp * 1.6f;
			float lx = cw / 2 - (lw + ic + 14) / 2;
			if (WxIcon.has(d[0])) WxIcon.draw(g, d[0], lx, y + 64 - ic * 0.25f, ic, 1, Theme.icon(dark));
			else g.icon("icons/" + d[0] + ".png", lx, y + 64 - ic * 0.25f, ic, ic, ink);
			ltext(false, lp, y + 64, lx + ic + 14, line, ink);
		}
		String bat = (batt >= 0 ? batt + "%  " : "") + T.charging;
		ctext(false, 26, ch - 70, cw / 2, bat, dimInk);
		ctext(false, 22, ch - 36, cw / 2, Tr.t("Tap to leave the night clock", "Atinge ecranul ca să ieși din ceasul de noapte"), dimInk);
	}

	// --- Brightness ------------------------------------------------------------------------

	/** A ring of radius R at CX CY with its right half filled. */
	private void halfMoon(float cx, float cy, float r, int color) {
		g.arc(cx, cy, r, 0, 360, 3, color);
		float[] xy = new float[2 * 19];
		for (int k = 0; k <= 18; k++) {
			double a = -Math.PI / 2 + k * Math.PI / 18;
			xy[2 * k] = cx + (float) Math.cos(a) * r;
			xy[2 * k + 1] = cy + (float) Math.sin(a) * r;
		}
		g.poly(xy, color);
	}

	/** A sun R units across at CX CY: a disc and eight rays. */
	private void sun(float cx, float cy, float r, int color) {
		float d = r * 0.42f;
		g.roundRect(cx - d, cy - d, 2 * d, 2 * d, d, color);
		float r0 = r * 0.62f, r1 = r, hw = Math.max(1.5f, r * 0.08f);
		for (int k = 0; k < 8; k++) {
			double a = k * Math.PI / 4;
			float ca = (float) Math.cos(a), sa = (float) Math.sin(a), nx = -sa * hw, ny = ca * hw;
			g.poly(new float[] { cx + ca * r0 + nx, cy + sa * r0 + ny, cx + ca * r1 + nx, cy + sa * r1 + ny, cx + ca * r1 - nx,
					cy + sa * r1 - ny, cx + ca * r0 - nx, cy + sa * r0 - ny }, color);
		}
	}

	/**
	 * A slider like the phone's brightness bar: a rounded track, the level filled from the bottom
	 * (VERTICAL) or the left, never less than a round end, with a sun in that end.
	 */
	private void pill(float x, float y, float w, float h, boolean vertical, float level) {
		int track = (barTrack & 0xFFFFFF) | 0x80000000, fill = barFill, mark = brightAuto ? 0xFFF59E0B : barIcon;
		float t = vertical ? w : h, len = vertical ? h : w, f = t + Math.max(0, Math.min(1, level)) * (len - t);
		g.roundRect(x, y, w, h, t / 2, track);
		if (vertical) {
			g.roundRect(x, y + h - f, w, f, t / 2, fill);
			sun(x + w / 2, y + h - t / 2, t * 0.3f, mark);
		} else {
			g.roundRect(x, y, f, h, t / 2, fill);
			sun(x + t / 2, y + h / 2, t * 0.3f, mark);
		}
	}

	/**
	 * The brightness bar near the left edge, like the phone's (the track half see-through), and
	 * over it a round button with a moon that switches between the dark and the light theme.
	 */
	private void drawBrightBar(float ch) {
		barCh = ch;
		float x = 50, bw = 84, bh = ch * 0.42f, gap = 24, top = (ch - bw - gap - bh) / 2, by = top + bw + gap;
		btnMoon[0] = x; btnMoon[1] = top; btnMoon[2] = bw; btnMoon[3] = bw;
		moonButton(x, top, bw);
		barArea[0] = x; barArea[1] = by; barArea[2] = bw; barArea[3] = bh;
		pill(x, by, bw, bh, true, brightLevel);
	}

	// --- Status line -----------------------------------------------------------------------

	private void footer(float fb) {
		btnLocate[1] = fb;
		btnBright[1] = fb;
		btnSensor[1] = fb;
		// v5.00 (Viorel): the four buttons in a floating glass pill.
		float pl = btnCity[0] - 12, pr = btnSensor[0] + btnSensor[2] + 12;
		card(pl, fb - 7, pr - pl, btnCity[3] + 14, (btnCity[3] + 14) / 2);
		footButton("city", btnCity, false);
		footButton("locate", btnLocate, autoLoc);
		footButton("bright", btnBright, brightBar);
		if (hasLight) footButton("sensor", btnSensor, sensorTheme);
		else buttonIcon("sensor", btnSensor[0] + 32, btnSensor[1] + 32, c.dim);
		float batLeft = cw - 40;
		float gy = fb + 22;
		if (batt >= 0) {
			float gx = cw - 40 - 44;
			g.rect(gx, gy, 40, 20, c.ink);
			g.rect(gx + 2, gy + 2, 36, 16, c.page);
			g.rect(gx + 5, gy + 5, Math.max(2, batt * 30 / 100), 10, c.ink);
			g.rect(gx + 40, gy + 6, 4, 8, c.ink);
			batLeft = rtext(true, 26, gy - 4, gx - 7, batt + "%", c.ink);
			if (charging) {
				g.icon("icons/bolt.png", batLeft - 16, gy + 2, 11, 17, c.ink);
				batLeft -= 16;
				float mp = fit(true, 26, batLeft - 10 - 330, T.charging);
				batLeft = rtext(true, mp, gy - 4 + (26 - mp) * 81 / 100, batLeft - 10, T.charging, c.ink);
			}
		}
		float x = btnSensor[0] + btnSensor[2] + 24, dl = batLeft - 30, dotsR = 0;
		if (lowPages > 1) {
			float dw = lowPages * 22 - 10, dx = cw / 2 - dw / 2;
			for (int k = 0; k < lowPages; k++) g.roundRect(dx + k * 22, fb + 26, 12, 12, 6, k == lowPage ? c.ink : c.dim);
			dl = dx - 30;
			dotsR = dx + dw + 30;
		}
		String ms = Tr.t("FARMER MODE", "MODUL FERMIER");
		// v5.25 (Viorel): on a parcel's screen "FARMER MODE" keeps its usual size and "updated" its place
		// on this row (it went over the date): Statistics · PDF, FARMER MODE, updated, before the dots;
		// when the three do not fit there, "updated" goes right of the dots, next to the battery.
		float modeW = farmer && tagLow ? g.width(true, 34, ms) + 30 : 0, updW = g.width(false, 24, T.updated + " 00:00") + 60;
		boolean updAfter = false;
		if (statsLow) {
			float statsW = g.width(true, 26, Tr.t("Statistics · PDF", "Statistică · PDF")) + 36 + 30;
			updAfter = parcel != null && farmer && tagLow && dotsR > 0 && x + statsW + modeW + updW > dl;
			x = statsButton(x, fb, 64, Math.max(120, updAfter ? (dl - x) * 0.45f : dl - x - modeW - updW - 30), 26) + 30;
		} else x += 6;
		if (farmer && tagLow) {
			// v3.10: landscape, right of the buttons, larger, centred on their row.
			// v5.10 (Viorel): room left for "updated" at the right, next to the battery.
			float p = fit(true, 34, Math.max(40, updAfter ? dl - x : Math.max((dl - x) * 0.5f, dl - x - updW)), ms);
			if (dl - x > 40) {
				ltext(true, p, fb + 32 - p * 0.56f, x, ms, c.accent);
				x += g.width(true, p, ms) + 30;
			}
		}
		footX = updAfter ? dotsR : x;
		footR = updAfter ? batLeft - 30 : dl;
		footRight = farmer && tagLow;
		drawUpdated();
		drawNote(fb);
	}

	/**
	 * A status-row button at B: its frame and its icon (WHICH: city, locate, bright, sensor),
	 * filled in ink when ON (the sun while its bar shows, the sensor theme while it is on).
	 */
	private void footButton(String which, float[] b, boolean on) {
		// v5.00: no frame; ON is a filled accent disc. v2.190 (Viorel): a fine 3D look, the chosen one pressed in.
		raised(b, on);
		buttonIcon(which, b[0] + 32, b[1] + 32, on ? onAccent() : c.ink);
	}

	/** v2.190 (Viorel): the capsule's names show until this time (ms). */
	public long labelsUntil;
	/** v2.190 (Viorel): the "updated" button shows its text until this time (ms), then only a round ⟳. */
	public long updOpenUntil;

	public boolean labelsShown() {
		return System.currentTimeMillis() < labelsUntil + LABEL_EASE;
	}

	/** v2.286: when the names began to show (ms). */
	public long labelsFrom;
	private static final long LABEL_EASE = 240;

	/** v2.286: how open the capsule is, 0-1: eases open when the names begin, closed again as they end. */
	public float labelsSpread() {
		long now = System.currentTimeMillis();
		float in = Math.min(1f, Math.max(0f, (now - labelsFrom) / (float) LABEL_EASE));
		float out = Math.min(1f, Math.max(0f, (labelsUntil + LABEL_EASE - now) / (float) LABEL_EASE));
		float v = Math.min(in, out);
		return v * v * (3 - 2 * v);
	}

	/** The names of the capsule's four buttons. */
	public static String[] footNames() {
		return new String[] { Tr.t("Towns", "Localități"), Tr.t("Location", "Localizare"), Tr.t("Brightness", "Luminozitate"), Tr.t("Theme", "Temă") };
	}

	private static int alpha(int col, float a) {
		return (Math.round(a * 255) << 24) | (col & 0xFFFFFF);
	}

	/**
	 * v2.190 (Viorel): a round button with a fine 3D look: a soft shadow under it, light at its top;
	 * ON: in the accent, pressed in (shade at its top) with a thin ring round it.
	 */
	private void raised(float[] b, boolean on) {
		float x = b[0], y = b[1], w = b[2], h = b[3], r = Math.min(w, h) / 2;
		if (on) {
			g.arc(x + w / 2, y + h / 2, r + 4, 0, 360, 4, alpha(c.accent, 0.35f));
			g.roundRect(x, y, w, h, r, c.accent);
			g.roundRect(x + 2, y + 1, w - 4, h * 0.42f, r * 0.9f, alpha(Gfx.BLACK, dark ? 0.22f : 0.16f));
			g.roundRect(x + 3, y + 4, w - 6, h - 7, r - 3, c.accent);
			return;
		}
		int base = dark ? mix(glass(), Gfx.WHITE, 0.06f) : mix(glass(), Gfx.WHITE, 0.6f);
		g.roundRect(x, y + 3, w, h, r, alpha(Gfx.BLACK, dark ? 0.45f : 0.16f));
		g.roundRect(x, y, w, h, r, dark ? mix(base, Gfx.BLACK, 0.25f) : mix(base, c.ink, 0.1f));
		g.roundRect(x + 1.5f, y + 1, w - 3, h - 3, r - 1.5f, base);
		g.roundRect(x + 6, y + 3, w - 12, h * 0.38f, r * 0.7f, alpha(Gfx.WHITE, dark ? 0.07f : 0.6f));
	}

	/** Design audit (2026-11-23): the icon on an accent disc, at least 3:1 (white, else the page or the ink). */
	private int onAccent() {
		// v2.180 (Viorel's theme file): the text on the accent is the theme's own accent_on colour.
		return Theme.onAcc(dark);
	}

	private void buttonIcon(String which, float cx, float cy, int ink) {
		if (which.equals("city")) g.icon("icons/btn-city.png", cx - 16, cy - 16, 32, 32, ink);
		else if (which.equals("locate")) {
			// A crosshair; accent while looking, gray while automatic location is off.
			// Filled while automatic location is on (the button draws the fill); accent while looking.
			// v3.026.01 (Viorel 21.12, "the GPS button went black"): never accent on the accent fill,
			// the crosshair vanished for as long as the app was looking for the position.
			int lc = locating && !autoLoc ? c.accent : ink;
			g.arc(cx, cy, 13, 0, 360, 3, lc);
			g.arc(cx, cy, 2.5f, 0, 360, 5, lc);
			g.rect(cx - 1.5f, cy - 22, 3, 8, lc);
			g.rect(cx - 1.5f, cy + 14, 3, 8, lc);
			g.rect(cx - 22, cy - 1.5f, 8, 3, lc);
			g.rect(cx + 14, cy - 1.5f, 8, 3, lc);
		} else if (which.equals("bright")) sun(cx, cy, 22, ink);
		else halfMoon(cx, cy, 17, ink);
	}

	/** The moon button (BW across at X, TOP): a thick ring, the crescent; inverted in the dark theme. */
	private void moonButton(float x, float top, float bw) {
		int ink = dark ? Gfx.WHITE : Gfx.BLACK, bg = dark ? Gfx.BLACK : Gfx.WHITE;
		float r = bw / 2, ring = bw / 12;
		g.roundRect(x, top, bw, bw, r, ink);
		g.roundRect(x + ring, top + ring, bw - 2 * ring, bw - 2 * ring, r - ring, bg);
		crescent(x + r, top + r, r * 0.46f, ink, bg);
	}

	/** A crescent of radius M at CX CY: a disc with another one, in BG, over its upper right. */
	private void crescent(float cx, float cy, float m, int ink, int bg) {
		g.roundRect(cx - m, cy - m, 2 * m, 2 * m, m, ink);
		float m2 = m * 0.8f;
		g.roundRect(cx + m * 0.42f - m2, cy - m * 0.42f - m2, 2 * m2, 2 * m2, m2, bg);
	}

	/**
	 * An icon for the ⚙︎ menu and the help, in a 64 x 64 unit box on GFX. The ones that are also a
	 * button on the screen (city, locate, bright, sensor, moon) are drawn as that button; the
	 * others as a plain line icon (refresh, unit, clock, light, dark, keepOn, lang-ro, lang-en,
	 * update, help, about, edge, pull, swipe).
	 */
	public void menuIcon(Gfx gfx, String which) {
		g = gfx;
		c = pal();
		int k = c.ink;
		float[] b = { 0, 0, 64, 64 };
		if (which.equals("city") || which.equals("locate") || which.equals("bright") || which.equals("sensor"))
			footButton(which, b, which.equals("sensor") && sensorTheme);
		else if (which.equals("moon")) moonButton(2, 2, 60);
		else if (which.equals("farm")) {
			// A sprout over a furrowed field (farmer mode, v2.50).
			g.rect(30, 20, 4, 26, k);
			g.poly(new float[] { 32, 30, 12, 24, 8, 10, 26, 14 }, k);
			g.poly(new float[] { 32, 24, 50, 8, 58, 18, 42, 30 }, k);
			g.rect(6, 48, 52, 4, k);
			g.rect(12, 56, 40, 4, k);
		} else if (which.equals("normal")) {
			// A sun and a cloud: back to the usual screen.
			sun(24, 24, 18, k);
			g.roundRect(18, 32, 40, 20, 10, k);
			g.roundRect(30, 22, 20, 20, 10, k);
		} else if (which.equals("parcel")) {
			// A pin over a field drawn in perspective.
			g.poly(new float[] { 4, 58, 60, 58, 50, 40, 14, 40 }, k);
			g.poly(new float[] { 8, 55, 56, 55, 48, 43, 16, 43 }, c.page);
			g.roundRect(20, 2, 24, 24, 12, k);
			g.poly(new float[] { 22, 18, 42, 18, 32, 44 }, k);
			g.roundRect(28, 10, 8, 8, 4, c.page);
		} else if (which.equals("viewbox")) {
			// v2.190: the glass box of the map views, with its ⌄.
			g.roundRect(6, 12, 52, 40, 12, k);
			g.roundRect(10, 16, 44, 32, 9, c.page);
			g.poly(new float[] { 22, 27, 26, 23, 32, 29, 38, 23, 42, 27, 32, 37 }, k);
		} else if (which.equals("sat")) {
			// v2.190: a satellite: the body between its two panels.
			g.roundRect(24, 24, 16, 16, 3, k);
			g.rect(4, 27, 17, 10, k);
			g.rect(43, 27, 17, 10, k);
			g.rect(20, 31, 4, 2, k);
			g.rect(40, 31, 4, 2, k);
			g.arc(32, 50, 8, 200, 140, 3, k);
		} else if (which.equals("cloud") || which.equals("rain")) {
			boolean r = which.equals("rain");
			float dy = r ? -8 : 0;
			g.roundRect(8, 28 + dy, 48, 22, 11, k);
			g.roundRect(18, 16 + dy, 24, 24, 12, k);
			g.roundRect(32, 22 + dy, 18, 18, 9, k);
			if (r) for (int i = 0; i < 3; i++) {
				float x = 18 + i * 13;
				g.poly(new float[] { x + 3, 48, x + 6, 56, x, 56 }, k);
				g.roundRect(x - 0.5f, 53, 7, 7, 3.5f, k);
			}
		} else if (which.equals("play")) {
			g.arc(32, 32, 24, 0, 360, 4, k);
			g.poly(new float[] { 26, 20, 46, 32, 26, 44 }, k);
		} else if (which.equals("refresh")) {
			g.arc(32, 32, 17, -50, 290, 4, k);
			g.poly(new float[] { 36, 7, 53, 21, 35, 28 }, k);
		} else if (which.equals("unit")) {
			// A thermometer.
			g.roundRect(25, 6, 14, 38, 7, k);
			g.roundRect(28, 9, 8, 32, 4, c.page);
			g.roundRect(21, 38, 22, 22, 11, k);
			g.rect(30, 22, 4, 20, k);
		} else if (which.equals("clock")) {
			g.arc(32, 32, 22, 0, 360, 4, k);
			g.rect(30, 15, 4, 19, k);
			g.rect(30, 30, 14, 4, k);
		} else if (which.equals("light")) sun(32, 32, 26, k);
		else if (which.equals("dark")) crescent(32, 32, 20, k, c.page);
		else if (which.equals("keepOn")) {
			// A phone with rays: the screen stays lit.
			g.roundRect(20, 6, 24, 44, 5, k);
			g.roundRect(23, 10, 18, 34, 3, c.page);
			g.rect(10, 22, 6, 3, k);
			g.rect(48, 22, 6, 3, k);
			g.rect(29, 54, 6, 6, k);
			g.rect(10, 32, 6, 3, k);
			g.rect(48, 32, 6, 3, k);
		} else if (which.startsWith("lang")) {
			String t = which.length() > 5 ? which.substring(5).toUpperCase() : "EN";
			g.roundRect(6, 12, 52, 40, 8, k);
			g.roundRect(9, 15, 46, 34, 6, c.page);
			ctext(true, 24, 18, 32, t, k);
		} else if (which.equals("update")) {
			g.rect(30, 6, 4, 30, k);
			g.poly(new float[] { 18, 30, 46, 30, 32, 46 }, k);
			g.rect(10, 52, 44, 4, k);
		} else if (which.equals("night")) {
			// A clock with a crescent: the night clock.
			g.arc(28, 36, 20, 0, 360, 4, k);
			g.rect(26, 22, 4, 15, k);
			g.rect(26, 34, 11, 4, k);
			crescent(50, 14, 11, k, c.page);
		} else if (which.equals("area")) {
			// Two houses: the neighbourhood.
			g.poly(new float[] { 4, 34, 22, 16, 40, 34 }, k);
			g.rect(9, 33, 26, 23, k);
			g.rect(13, 37, 18, 15, c.page);
			g.rect(19, 42, 6, 10, k);
			g.poly(new float[] { 30, 26, 45, 12, 60, 26 }, k);
			g.rect(37, 25, 19, 31, k);
			g.rect(41, 29, 11, 23, c.page);
			g.rect(44, 44, 5, 8, k);
		} else if (which.equals("compass")) {
			g.arc(32, 32, 24, 0, 360, 3, k);
			g.poly(new float[] { 32, 10, 40, 34, 32, 30, 24, 34 }, c.accent);
			g.poly(new float[] { 32, 54, 24, 30, 32, 34, 40, 30 }, k);
		} else if (which.equals("help") || which.equals("about")) {
			g.arc(32, 32, 24, 0, 360, 4, k);
			ctext(true, 34, 13, 32, which.equals("help") ? "?" : "i", k);
		} else if (which.equals("edge")) {
			// The left edge with an up-down arrow.
			g.rect(8, 4, 4, 56, k);
			g.rect(30, 16, 4, 32, k);
			g.poly(new float[] { 22, 18, 42, 18, 32, 6 }, k);
			g.poly(new float[] { 22, 46, 42, 46, 32, 58 }, k);
		} else if (which.equals("pull")) {
			g.rect(8, 6, 48, 4, k);
			g.rect(30, 14, 4, 30, k);
			g.poly(new float[] { 20, 40, 44, 40, 32, 56 }, k);
		} else if (which.equals("swipe")) {
			g.rect(14, 30, 36, 4, k);
			g.poly(new float[] { 18, 22, 18, 42, 6, 32 }, k);
			g.poly(new float[] { 46, 22, 46, 42, 58, 32 }, k);
		} else if (which.equals("widget")) {
			// Four tiles of the home screen, one of them wide.
			g.roundRect(6, 6, 52, 22, 5, k);
			g.roundRect(9, 9, 46, 16, 3, c.page);
			g.roundRect(6, 34, 22, 24, 5, k);
			g.roundRect(9, 37, 16, 18, 3, c.page);
			g.roundRect(36, 34, 22, 24, 5, k);
		} else if (which.equals("tornado")) {
			// A funnel: bands narrowing downwards and leaning (v2.40).
			float[][] bands = { { 6, 8, 52 }, { 11, 18, 42 }, { 17, 28, 31 }, { 23, 38, 21 }, { 27, 48, 13 }, { 29, 56, 7 } };
			for (float[] x : bands) g.roundRect(x[0], x[1], x[2], 6, 3, k);
		} else if (which.equals("quake")) {
			// A seismograph line.
			float[] xs = { 4, 16, 21, 27, 33, 39, 45, 60 }, ys = { 32, 32, 18, 50, 8, 56, 32, 32 };
			for (int i = 0; i + 1 < xs.length; i++) {
				float dx = xs[i + 1] - xs[i], dy = ys[i + 1] - ys[i], len = (float) Math.sqrt(dx * dx + dy * dy);
				float nx = -dy / len * 2.2f, ny = dx / len * 2.2f;
				g.poly(new float[] { xs[i] + nx, ys[i] + ny, xs[i + 1] + nx, ys[i + 1] + ny, xs[i + 1] - nx, ys[i + 1] - ny, xs[i] - nx, ys[i] - ny }, k);
			}
		} else if (which.equals("bell")) {
			// A bell: the notifications.
			g.roundRect(18, 8, 28, 30, 14, k);
			g.poly(new float[] { 18, 23, 46, 23, 52, 46, 12, 46 }, k);
			g.roundRect(8, 44, 48, 6, 3, k);
			g.roundRect(26, 50, 12, 10, 5, k);
			g.rect(30, 3, 4, 8, k);
		} else if (which.equals("log")) {
			// A page with lines.
			g.roundRect(10, 4, 44, 56, 6, k);
			g.roundRect(14, 8, 36, 48, 4, c.page);
			for (int i = 0; i < 4; i++) g.rect(19, 16 + i * 10, i == 3 ? 16 : 26, 4, k);
		} else if (which.equals("share")) {
			// Three dots joined: share the app.
			float[][] pt = { { 46, 14 }, { 16, 32 }, { 46, 50 } };
			for (int i = 0; i < 2; i++) {
				float x0 = pt[1][0], y0 = pt[1][1], x1 = pt[i * 2][0], y1 = pt[i * 2][1];
				float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy), nx = -dy / len * 2, ny = dx / len * 2;
				g.poly(new float[] { x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, x0 - nx, y0 - ny }, k);
			}
			for (float[] q : pt) g.roundRect(q[0] - 8, q[1] - 8, 16, 16, 8, k);
		} else if (which.equals("transfer")) {
			// Two phones with arrows between them: Export / Import (v4.30).
			g.roundRect(2, 8, 20, 48, 4, k);
			g.roundRect(5, 13, 14, 36, 2, c.page);
			g.roundRect(42, 8, 20, 48, 4, k);
			g.roundRect(45, 13, 14, 36, 2, c.page);
			g.rect(24, 22, 10, 4, k);
			g.poly(new float[] { 33, 17, 33, 31, 40, 24 }, k);
			g.rect(30, 38, 10, 4, k);
			g.poly(new float[] { 31, 33, 31, 47, 24, 40 }, k);
		} else if (which.equals("textsize")) {
			// A small and a large A: the text size.
			ctext(true, 22, 30, 17, "A", k);
			ctext(true, 40, 14, 42, "A", k);
		} else if (which.equals("roll")) {
			// Two boxes side by side with an arrow under them.
			g.roundRect(4, 10, 26, 22, 4, k);
			g.roundRect(34, 10, 26, 22, 4, k);
			g.rect(12, 44, 34, 4, k);
			g.poly(new float[] { 44, 38, 44, 54, 56, 46 }, k);
		} else moreIcons(which, k);
	}

	/** v3.90 (Viorel): one picture for each Help entry, none used twice. */
	private void moreIcons(String which, int k) {
		int p = c.page, a = c.accent;
		if (which.equals("hours")) {
			for (int i = 0; i < 3; i++) {
				g.roundRect(4 + i * 20, 8, 16, 48, 4, k);
				g.roundRect(7 + i * 20, 20, 10, 33, 2, p);
				g.roundRect(9 + i * 20, 30, 6, 6, 3, k);
			}
		} else if (which.equals("soil")) {
			g.roundRect(22, 20, 20, 20, 10, a);
			g.poly(new float[] { 32, 4, 23, 26, 41, 26 }, a);
			g.rect(6, 46, 52, 4, k);
			g.rect(12, 54, 40, 4, k);
		} else if (which.equals("grid4")) {
			for (int i = 0; i < 4; i++) {
				float x = 6 + (i % 2) * 28, y = 6 + (i / 2) * 28;
				g.roundRect(x, y, 24, 24, 5, k);
				g.roundRect(x + 3, y + 9, 18, 12, 3, p);
			}
		} else if (which.equals("us") || which.equals("mph") || which.equals("degf") || which.equals("c12") || which.equals("quakebox")) {
			String t = which.equals("us") ? "US" : which.equals("mph") ? "mph" : which.equals("degf") ? "°F" : which.equals("c12") ? "12/24" : "M3+";
			g.roundRect(4, 10, 56, 44, 8, k);
			g.roundRect(7, 13, 50, 38, 6, p);
			ctext(true, fit(true, 26, 44, t), 18, 32, t, k);
		} else if (which.equals("bubble")) {
			g.roundRect(4, 6, 56, 40, 8, k);
			g.roundRect(7, 9, 50, 34, 6, p);
			g.poly(new float[] { 14, 44, 28, 44, 12, 58 }, k);
			for (int i = 0; i < 3; i++) g.rect(13, 16 + i * 8, i == 2 ? 22 : 38, 4, k);
		} else if (which.equals("layers")) {
			g.rect(6, 12, 52, 10, a);
			g.rect(6, 26, 52, 10, k);
			g.rect(6, 40, 52, 10, k);
			g.rect(6, 54, 52, 4, k);
		} else if (which.equals("dots")) {
			for (int i = 0; i < 3; i++) g.roundRect(26, 4 + i * 21, 12, 12, 6, k);
		} else if (which.equals("gps") || which.equals("autoloc")) {
			g.arc(32, 32, 20, 0, 360, 4, k);
			g.rect(30, 2, 4, 10, k);
			g.rect(30, 52, 4, 10, k);
			g.rect(2, 30, 10, 4, k);
			g.rect(52, 30, 10, 4, k);
			if (which.equals("gps")) g.roundRect(24, 24, 16, 16, 8, 0xFF3D7BE0);
			else ctext(true, 20, 21, 32, "A", k);
		} else if (which.equals("table")) {
			g.roundRect(6, 10, 52, 44, 5, k);
			g.roundRect(9, 13, 46, 38, 3, p);
			g.rect(9, 24, 46, 3, k);
			g.rect(9, 37, 46, 3, k);
			g.rect(25, 13, 3, 38, k);
			g.rect(41, 13, 3, 38, k);
		} else if (which.equals("map")) {
			g.poly(new float[] { 4, 14, 21, 8, 21, 52, 4, 58 }, k);
			g.poly(new float[] { 24, 8, 40, 14, 40, 58, 24, 52 }, a);
			g.poly(new float[] { 43, 14, 60, 8, 60, 52, 43, 58 }, k);
		} else if (which.equals("shield")) {
			g.poly(new float[] { 32, 4, 56, 12, 54, 36, 32, 60, 10, 36, 8, 12 }, k);
			g.poly(new float[] { 32, 9, 51, 15, 49, 35, 32, 54, 15, 35, 13, 15 }, p);
			g.rect(29, 18, 6, 18, k);
			g.rect(29, 40, 6, 6, k);
		} else if (which.equals("check")) {
			g.roundRect(6, 6, 52, 52, 8, k);
			g.roundRect(9, 9, 46, 46, 6, p);
			g.poly(new float[] { 15, 32, 21, 26, 29, 34, 45, 18, 51, 24, 29, 46 }, k);
		} else if (which.equals("retry")) {
			g.rect(22, 6, 4, 26, k);
			g.poly(new float[] { 12, 28, 36, 28, 24, 42 }, k);
			g.rect(6, 52, 52, 4, k);
			g.poly(new float[] { 40, 10, 44, 6, 60, 22, 56, 26 }, a);
			g.poly(new float[] { 56, 6, 60, 10, 44, 26, 40, 22 }, a);
		} else if (which.equals("updnew")) {
			g.arc(32, 32, 26, 0, 360, 4, k);
			g.rect(30, 14, 4, 22, k);
			g.poly(new float[] { 20, 32, 44, 32, 32, 46 }, k);
		} else if (which.equals("wifi")) {
			for (int i = 1; i <= 3; i++) g.arc(32, 52, i * 13, 225, 90, 5, i == 3 ? faint(k) : k);
			g.roundRect(27, 47, 10, 10, 5, k);
			ltext(true, 16, 40, 46, "6", k);
		} else if (which.equals("wxicon")) {
			WxIcon.draw(g, "partly-day", 2, 2, 60, 1, Theme.icon(dark));
		} else if (which.equals("camera")) {
			g.roundRect(16, 2, 32, 60, 7, k);
			g.roundRect(19, 5, 26, 54, 5, p);
			g.roundRect(29, 8, 6, 6, 3, k);
			g.rect(21, 9, 6, 3, a);
			g.rect(37, 9, 6, 3, a);
		} else if (which.equals("tap")) {
			g.arc(32, 22, 15, 0, 360, 3, a);
			g.roundRect(27, 18, 10, 40, 5, k);
			g.roundRect(37, 34, 9, 22, 4, k);
			g.roundRect(18, 36, 9, 20, 4, k);
		} else if (which.equals("info")) {
			g.roundRect(4, 8, 56, 48, 8, k);
			g.rect(4, 22, 56, 3, p);
			g.roundRect(7, 25, 50, 28, 5, p);
			ctext(true, 24, 25, 32, "i", k);
		} else if (which.equals("row")) {
			for (int i = 0; i < 3; i++) g.roundRect(4 + i * 20, 14, 16, 22, 4, k);
			g.rect(14, 46, 36, 4, k);
			g.poly(new float[] { 16, 40, 16, 56, 6, 48 }, k);
			g.poly(new float[] { 48, 40, 48, 56, 58, 48 }, k);
		} else if (which.equals("pages")) {
			g.roundRect(4, 6, 24, 44, 5, k);
			g.roundRect(7, 9, 18, 38, 3, p);
			g.roundRect(36, 6, 24, 44, 5, k);
			for (int i = 0; i < 3; i++) g.roundRect(20 + i * 10, 54, 6, 6, 3, i == 1 ? a : k);
		} else if (which.equals("gear")) {
			for (int i = 0; i < 8; i++) {
				double r = Math.PI * i / 4;
				g.roundRect(32 + (float) (21 * Math.cos(r)) - 6, 32 + (float) (21 * Math.sin(r)) - 6, 12, 12, 3, k);
			}
			g.roundRect(12, 12, 40, 40, 20, k);
			g.roundRect(24, 24, 16, 16, 8, p);
		} else if (which.equals("auto")) {
			g.arc(32, 32, 22, -50, 290, 4, k);
			g.poly(new float[] { 38, 4, 56, 16, 37, 24 }, k);
			ctext(true, 22, 20, 32, "A", k);
		} else if (which.equals("palette")) {
			g.roundRect(4, 4, 56, 56, 28, k);
			g.roundRect(8, 8, 48, 48, 24, p);
			int[] ic = Theme.icon(dark);
			g.roundRect(16, 16, 12, 12, 6, ic[0]);
			g.roundRect(36, 14, 12, 12, 6, ic[1]);
			g.roundRect(40, 34, 12, 12, 6, ic[2]);
			g.roundRect(18, 36, 12, 12, 6, a);
		} else if (which.equals("bellp")) {
			menuIcon(g, "bell");
			g.poly(new float[] { 46, 20, 52, 6, 62, 4, 58, 16 }, a);
		} else if (which.equals("warn")) {
			g.poly(new float[] { 32, 4, 61, 56, 3, 56 }, k);
			g.poly(new float[] { 32, 14, 52, 51, 12, 51 }, p);
			g.rect(30, 24, 4, 16, k);
			g.rect(30, 44, 4, 4, k);
		} else if (which.equals("sleep")) {
			crescent(26, 36, 22, k, p);
			ltext(true, 18, 4, 40, "z", k);
			ltext(true, 14, 16, 50, "z", k);
		} else if (which.equals("widgetplus")) {
			g.roundRect(6, 6, 52, 22, 5, k);
			g.roundRect(9, 9, 46, 16, 3, p);
			g.roundRect(6, 34, 22, 24, 5, k);
			g.rect(44, 34, 4, 24, a);
			g.rect(34, 44, 24, 4, a);
		} else if (which.equals("bigcompass")) {
			g.arc(32, 32, 27, 0, 360, 4, k);
			g.poly(new float[] { 32, 10, 38, 32, 26, 32 }, a);
			g.poly(new float[] { 32, 54, 38, 32, 26, 32 }, k);
			g.roundRect(28, 28, 8, 8, 4, p);
		} else if (which.equals("chart")) {
			g.rect(4, 56, 56, 4, k);
			int[] hs = { 18, 34, 26, 44 };
			for (int i = 0; i < 4; i++) g.roundRect(7 + i * 13, 54 - hs[i], 10, hs[i], 2, i == 3 ? a : k);
			for (int i = 0; i < 7; i++) g.rect(4 + i * 8, 28, 5, 3, a);
		}
	}

	/** A short notice over the status row after a button (MainActivity clears it after 1.5 s). */
	public String note = "";
	/** The notice under the line under the town (after a tap on the town's name). */
	public boolean noteTop;

	/** v2.290 (Viorel 12.12): the notice about the warnings feed goes in the free space under the earthquake button, not over the boxes. */
	public boolean noteLow;
	private float noteLowY = -1;

	private void drawNote(float fb) {
		float ly = noteLowY;
		noteLowY = -1;
		if (note.length() == 0) return;
		String[] ln = note.split("\n");
		float p = 30;
		for (String l : ln) p = Math.min(p, fit(true, 30, cw - 160, l));
		float tw = 0;
		for (String l : ln) tw = Math.max(tw, g.width(true, p, l));
		float w = tw + 56, h = 66 + (ln.length - 1) * p * 1.25f, x = (cw - w) / 2, y = fb - h - 18;
		if (noteTop) {
			x = 40;
			y = 116;
		} else if (noteLow && ly > 0) y = ly - h;
		g.roundRect(x, y, w, h, 33, edge());
		g.roundRect(x + 1.5f, y + 1.5f, w - 3, h - 3, 31.5f, mix(glass(), c.page, dark ? 0f : 0.2f));
		for (int i = 0; i < ln.length; i++) ctext(true, p, y + (66 - p * 1.12f) / 2 + i * p * 1.25f, x + w / 2, ln[i], c.ink);
	}

	/** v5.00: where the "updated" pill is (a tap refreshes); W 0 when not shown. */
	public final float[] updArea = { 0, 0, 0, 0 };

	// --- v2.353 (Viorel 26.12): the (?), in Farmer mode; v2.354: always ----------------------------------------------

	/** The "?" (without its dot) as a thin line, x and y in canvas units from the button's middle. */
	public static final float[] HELP_SIGN = helpSign();
	/** Where the (?) is (with the room around it); W 0 when not shown. */
	public final float[] helpArea = { 0, 0, 0, 0 };

	private static float[] helpSign() {
		int arc = 56, tail = 20, o = 0;
		float[] q = new float[2 * (arc + tail)];
		for (int i = 0; i < arc; i++) {
			double t = Math.toRadians(180 + 4 * i);
			q[o++] = (float) (5.6 * Math.cos(t));
			q[o++] = (float) (-5 + 5.6 * Math.sin(t));
		}
		float x = q[o - 2], y = q[o - 1];
		for (int i = 1; i <= tail; i++) {
			float t = i / (float) tail, u = 1 - t;
			q[o++] = u * u * u * x + 3 * u * u * t * (x - 1.7f);
			q[o++] = u * u * u * y + 3 * u * u * t * (y + 2) + 3 * u * t * t * 1.9f + t * t * t * 5.2f;
		}
		return q;
	}

	/** The (?) button at CX CY, drawn as "updated" (floatUpdated): the same glass, edge and shadow. */
	private void helpButton(float cx, float cy) {
		float ph = 52, px = cx - ph / 2, py = cy - ph / 2;
		helpArea[0] = px - 10; helpArea[1] = py - 10; helpArea[2] = ph + 20; helpArea[3] = ph + 20;
		if (helpHidden) return;
		g.roundRect(px, py + 3, ph, ph, ph / 2, alpha(Gfx.BLACK, dark ? 0.45f : 0.16f));
		frost(roundRectPoly(px, py, ph, ph, ph / 2));
		float[] q = HELP_SIGN;
		for (int i = 0; i + 3 < q.length; i += 2) {
			seg(cx + q[i], cy + q[i + 1], cx + q[i + 2], cy + q[i + 3], 2.2f, c.dim);
			g.roundRect(cx + q[i] - 1.1f, cy + q[i + 1] - 1.1f, 2.2f, 2.2f, 1.1f, c.dim);
		}
		g.roundRect(cx + q[q.length - 2] - 1.1f, cy + q[q.length - 1] - 1.1f, 2.2f, 2.2f, 1.1f, c.dim);
		g.roundRect(cx - 1.55f, cy + 10.2f - 1.55f, 3.1f, 3.1f, 1.55f, c.dim);
	}

	/** The compass or the map is open over the screen, with its own (?): this one keeps its place, not drawn. */
	public boolean helpHidden;

	/** The (?) belongs on the screen: not over the earthquake's information nor the night clock. */
	private boolean helpOn() {
		return !quakeOn && !nightClock;
	}

	/** The (?) again on GFX, over the Statistics open in the page. */
	public void drawHelp(Gfx gfx) {
		if (helpArea[2] <= 0 || !helpOn()) return;
		Gfx keep = g;
		g = gfx;
		helpButton(helpArea[0] + helpArea[2] / 2, helpArea[1] + helpArea[3] / 2);
		g = keep;
	}

	/** Two arrows around a circle (refresh), radius R at CX CY. */
	private void refreshIcon(float cx, float cy, float r, int col) {
		g.arc(cx, cy, r, 200, 120, 2.6f, col);
		g.arc(cx, cy, r, 20, 120, 2.6f, col);
		float a1 = (float) Math.toRadians(320), a2 = (float) Math.toRadians(140);
		float x1 = cx + r * (float) Math.cos(a1), y1 = cy + r * (float) Math.sin(a1), x2 = cx + r * (float) Math.cos(a2), y2 = cy + r * (float) Math.sin(a2);
		g.poly(new float[] { x1 - 5, y1 - 3, x1 + 5, y1 - 4, x1 + 1, y1 + 5 }, col);
		g.poly(new float[] { x2 + 5, y2 + 3, x2 - 5, y2 + 4, x2 - 1, y2 - 5 }, col);
	}

	/** v2.190 (Viorel): "updated" as a floating button over the page, its right edge at RIGHT, its middle at MID;
	 * with its text while updating, for a few seconds after, or when the data could not come; else a round ⟳. */
	private void floatUpdated(float right, float mid) {
		updArea[2] = 0;
		String upd = "";
		boolean bold = false;
		if (busy) upd = T.updating;
		else if (fetched > 0) {
			Calendar cal = Zone.now();
			cal.setTimeInMillis(fetched);
			String when = Texts.clock(String.format("%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)), clk12);
			upd = T.updated + " " + when + (source.length() > 0 && !source.equals("Open-Meteo") ? " · " + source : "");
			if (offline) {
				upd = "! " + T.noData + " " + when;
				bold = true;
			}
		}
		if (upd.length() == 0) return;
		long now = System.currentTimeMillis();
		// v2.190 (Viorel): while updating the arrow turns with a running arc round it, as on the earthquakes page,
		// also as the small circle; at the end a tick (or "!") for a moment, then the time for a few seconds.
		boolean spin = busy, done = !busy && now < updDoneUntil;
		updAnim = spin || done;
		boolean open = offline && !done || now < updOpenUntil && !spin;
		float ph = 52, py = mid - ph / 2;
		if (!open) {
			float px = right - ph;
			g.roundRect(px, py + 3, ph, ph, ph / 2, alpha(Gfx.BLACK, dark ? 0.45f : 0.16f));
			frost(roundRectPoly(px, py, ph, ph, ph / 2));
			updMark(px + ph / 2, mid, 12, c.accent, spin, done, now);
			updArea[0] = px - 10; updArea[1] = py - 10; updArea[2] = ph + 20; updArea[3] = ph + 20;
			return;
		}
		float up = fit(bold, 24, cw * 0.62f, upd), tw = g.width(bold, up, upd), pw = tw + 64, px = right - pw;
		g.roundRect(px, py + 3, pw, ph, ph / 2, alpha(Gfx.BLACK, dark ? 0.45f : 0.16f));
		frost(roundRectPoly(px, py, pw, ph, ph / 2));
		updMark(px + 27, mid, 12, bold ? c.ink : c.accent, spin, done, now);
		ltext(bold, up, mid - up * 0.56f, px + 46, upd, bold ? c.ink : c.dim);
		updArea[0] = px; updArea[1] = py - 6; updArea[2] = pw; updArea[3] = ph + 12;
	}

	// --- v2.230 (Viorel): the "Earthquake" button --------------------------------------------------

	/** The quakes of the last 24 h from other countries around the town (for the felt ones), or null. */
	public List<Quakes.Quake> quakesFelt;
	/** Where the button is (canvas units; W 0 when not shown) and until when it shows its name and moves. */
	public final float[] quakeArea = { 0, 0, 0, 0 };
	public long quakeOpenUntil;
	private String quakeKey = "";

	/** The newest quake of today (the town's day) in its country, or felt here from another one; null: none. */
	public Quakes.Quake quakeToday() {
		Calendar k = (Calendar) now.clone();
		int y = k.get(Calendar.YEAR), d = k.get(Calendar.DAY_OF_YEAR);
		Quakes.Quake best = null;
		for (int pass = 0; pass < 2; pass++) {
			List<Quakes.Quake> l = pass == 0 ? quakes : quakesFelt;
			if (l == null) continue;
			for (Quakes.Quake q : l) {
				if (pass == 1 && q.felt < 2) continue;
				k.setTimeInMillis(q.time);
				if (k.get(Calendar.YEAR) != y || k.get(Calendar.DAY_OF_YEAR) != d) continue;
				if (best == null || q.time > best.time) best = q;
			}
		}
		return best;
	}

	/**
	 * A floating button like "updated": its left edge at LEFT, its middle at MID, at most MAXW wide.
	 * It shows only on a day with an earthquake in the country (or one felt here from elsewhere) and
	 * goes at the day's end. For as long as "updated" shows its text, it shows "Earthquake" and its
	 * line shakes; then only the round button. A tap opens the Earthquakes page.
	 */
	private void quakeButton(float left, float mid, float maxW) {
		quakeArea[2] = 0;
		Quakes.Quake q = quakeToday();
		if (q == null) return;
		long t = System.currentTimeMillis();
		String key = q.id + q.time;
		if (!key.equals(quakeKey)) {
			// A new earthquake: the button opens and moves for a while, as "updated" does.
			quakeKey = key;
			quakeOpenUntil = Math.max(quakeOpenUntil, t + 4000);
		}
		boolean open = t < quakeOpenUntil || t < updOpenUntil;
		float ph = 52, py = mid - ph / 2;
		String name = Tr.t("Earthquake", "Cutremur");
		float up = fit(true, 24, Math.max(60, maxW - 74), name), tw = g.width(true, up, name), pw = open ? tw + ph + 24 : ph;
		g.roundRect(left, py + 3, pw, ph, ph / 2, alpha(Gfx.BLACK, dark ? 0.45f : 0.16f));
		frost(roundRectPoly(left, py, pw, ph, ph / 2));
		quakeMark(left + ph / 2, mid, 13, c.accent, open ? t : -1);
		if (open) ltext(true, up, mid - up * 0.56f, left + ph + 4, name, c.ink);
		quakeArea[0] = left - 10; quakeArea[1] = py - 10; quakeArea[2] = pw + 20; quakeArea[3] = ph + 20;
		if (open) updAnim = true;
	}

	/** A seismograph's line in a circle at CX CY (half width R); NOW >= 0: it shakes, with a ring going out. */
	private void quakeMark(float cx, float cy, float r, int col, long now) {
		float a = 1;
		if (now >= 0) {
			float ph = (now % 1200) / 1200f;
			g.arc(cx, cy, r + 4 + ph * 8, 0, 360, 2.2f, alpha(col, 0.5f * (1 - ph)));
			a = 0.55f + 0.45f * (float) Math.abs(Math.sin(now / 90.0));
		}
		float[] xs = { -1f, -0.6f, -0.35f, -0.05f, 0.25f, 0.5f, 0.7f, 1f }, ys = { 0, 0, -0.75f, 0.85f, -0.55f, 0.3f, 0, 0 };
		for (int k = 0; k + 1 < xs.length; k++)
			seg(cx + xs[k] * r, cy + ys[k] * r * a, cx + xs[k + 1] * r, cy + ys[k + 1] * r * a, 2.6f, col);
	}

	/** A line from X1 Y1 to X2 Y2, W thick (round enough at this size). */
	private void seg(float x1, float y1, float x2, float y2, float w, int col) {
		float dx = x2 - x1, dy = y2 - y1, l = (float) Math.sqrt(dx * dx + dy * dy);
		if (l == 0) return;
		float nx = -dy / l * w / 2, ny = dx / l * w / 2;
		g.poly(new float[] { x1 + nx, y1 + ny, x2 + nx, y2 + ny, x2 - nx, y2 - ny, x1 - nx, y1 - ny }, col);
	}

	/** v2.190: when the update ended (tick or "!" until then) and whether the button is animating now. */
	public long updDoneUntil;
	public boolean updAnim;

	/** The mark of the floating button: ⟳, turning with a running arc while busy, then a tick or "!". */
	private void updMark(float cx, float cy, float r, int col, boolean spin, boolean done, long now) {
		if (done) {
			if (offline) {
				float th = 26;
				ctext(true, th, cy - th * 0.56f, cx, "!", 0xFFE0524A);
			} else g.poly(new float[] { cx - 9, cy + 1, cx - 2, cy + 8, cx + 10, cy - 7, cx + 10, cy - 3, cx - 2, cy + 12, cx - 9, cy + 5 }, 0xFF4FBF7F);
			return;
		}
		if (!spin) {
			refreshIcon(cx, cy, r, col);
			return;
		}
		float R = r + 8;
		g.arc(cx, cy, R, 0, 360, 2.4f, alpha(col, 0.2f));
		g.arc(cx, cy, R, (now % 1400) * 360f / 1400 - 90, 100, 2.4f, col);
		float rot = (now % 900) * 360f / 900;
		g.arc(cx, cy, r, 200 + rot, 120, 2.6f, col);
		g.arc(cx, cy, r, 20 + rot, 120, 2.6f, col);
		float a1 = (float) Math.toRadians(320 + rot), a2 = (float) Math.toRadians(140 + rot);
		float x1 = cx + r * (float) Math.cos(a1), y1 = cy + r * (float) Math.sin(a1), x2 = cx + r * (float) Math.cos(a2), y2 = cy + r * (float) Math.sin(a2);
		g.poly(turn(new float[] { -5, -3, 5, -4, 1, 5 }, x1, y1, rot), col);
		g.poly(turn(new float[] { 5, 3, -5, 4, -1, -5 }, x2, y2, rot), col);
	}

	/** Offsets turned by DEG degrees and moved to (X, Y). */
	private static float[] turn(float[] d, float x, float y, float deg) {
		double a = Math.toRadians(deg);
		float co = (float) Math.cos(a), si = (float) Math.sin(a);
		float[] o = new float[d.length];
		for (int k = 0; k < d.length; k += 2) {
			o[k] = x + d[k] * co - d[k + 1] * si;
			o[k + 1] = y + d[k] * si + d[k + 1] * co;
		}
		return o;
	}

	/** v2.190: the "updated" button floats over the page (phone portrait and landscape). */
	public boolean updFloat;

	/** "updated 12:34" under the line, at the right. */
	private void drawUpdated() {
		updArea[2] = 0;
		String upd = "";
		boolean bold = false;
		if (busy) {
			upd = T.updating;
		} else if (fetched > 0) {
			Calendar cal = Zone.now();
			cal.setTimeInMillis(fetched);
			String when = Texts.clock(String.format("%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)), clk12);
			upd = T.updated + " " + when + (source.length() > 0 && !source.equals("Open-Meteo") ? " · " + source : "");
			if (offline) {
				upd = "! " + T.noData + " " + when + (failReason.length() > 0 ? " · " + failReason : "");
				bold = true;
			}
		}
		if (upd.length() == 0) return;
		if (updHead && footR - footX > 120) {
			// v5.03 (Viorel): phone landscape: on the buttons' row, right of them.
			float fb = btnCity[1], x = footX + 34;
			float up = fit(bold, 24, footR - x, upd), tw = g.width(bold, up, upd), mid = fb + 32;
			if (footRight) x = footR - tw;
			refreshIcon(x - 16, mid, up * 0.42f, bold ? c.ink : c.accent);
			ltext(bold, up, mid - up * 0.56f, x, upd, bold ? c.ink : c.dim);
			updArea[0] = x - 34; updArea[1] = mid - 30; updArea[2] = tw + 40; updArea[3] = 60;
		} else if (band > 0 && !updHead) {
			// v5.01 (Viorel): in the camera band, left of the connection icon (clear of the camera in the middle).
			float right = clockLeft - 16, left = cw / 2f + 44, mid = lift - band / 2;
			int dot = upd.indexOf(" · ");
			if (dot > 0) {
				// v5.10 (Viorel): "updated 05:46" over "MET Norway", so neither shrinks much.
				String a = upd.substring(0, dot), b = upd.substring(dot + 3);
				float pa = fit(bold, Math.min(22, band * 0.3f), right - left - 30, a), pb = fit(bold, Math.min(19, band * 0.26f), right - left - 30, b);
				float wa = g.width(bold, pa, a), wb = g.width(bold, pb, b), tw = Math.max(wa, wb), gap = 2;
				float top = mid - (pa + pb + gap) * 0.56f;
				rtext(bold, pa, top, right, a, bold ? c.ink : c.dim);
				rtext(bold, pb, top + pa * 1.12f + gap, right, b, bold ? c.ink : c.dim);
				refreshIcon(right - tw - 16, mid, pa * 0.42f, bold ? c.ink : c.accent);
				updArea[0] = right - tw - 34; updArea[1] = mid - 30; updArea[2] = tw + 40; updArea[3] = 60;
				return;
			}
			float up = fit(bold, Math.min(24, band * 0.36f), right - left - 30, upd), tw = g.width(bold, up, upd);
			if (up < 13) {
				upd = upd.substring(upd.lastIndexOf(' ') + 1);
				up = fit(bold, Math.min(24, band * 0.36f), right - left - 30, upd);
				tw = g.width(bold, up, upd);
			}
			float x = right - tw;
			rtext(bold, up, mid - up * 0.5f, right, upd, bold ? c.ink : c.dim);
			refreshIcon(x - 16, mid, up * 0.42f, bold ? c.ink : c.accent);
			updArea[0] = x - 34; updArea[1] = mid - 30; updArea[2] = tw + 40; updArea[3] = 60;
		} else if (updHead) {
			// Landscape: in the header, left of the clock.
			rtext(bold, fit(bold, 25, 360, upd), 30, clockLeft - 24, upd, bold ? c.ink : c.dim);
		} else {
			// Clear of "FARMER MODE" at the left, and of the dots in the middle when there are several screens.
			float room = pages > 1 ? cw / 2f - (pages * 22 - 10) / 2f - 24 - 40 : cw - 80 - Math.max(40, farmTagW);
			// v5.00 (Viorel): a glass pill; a tap on it refreshes.
			float up = fit(bold, 23, room - 60, upd), tw = g.width(bold, up, upd), ph = 42, py = 104, px = cw - 40 - tw - 58;
			card(px, py, tw + 58, ph, ph / 2);
			refreshIcon(px + 24, py + ph / 2, 11, bold ? c.ink : c.accent);
			ltext(bold, up, py + (ph - up * 1.12f) / 2 + 1, px + 42, upd, bold ? c.ink : c.dim);
			updArea[0] = px; updArea[1] = py - 6; updArea[2] = tw + 58; updArea[3] = ph + 12;
		}
	}

	/** How much of the next box shows at the end of a row (units). */
	private float peekW = 30;
	private boolean chartFull;

	/** Landscape (phone): "updated" goes in the header next to the clock. */
	private boolean updHead;
	/** v5.03: the free part of the buttons' row (after the buttons and FARMER MODE, before the battery). */
	private float footX, footR;
	/** v5.10: "updated" at the right of the buttons' row (farmer mode: next to the battery). */
	private boolean footRight;

	// --- Design audit (2026-11-23): what TalkBack reads on the canvas -----------------------------

	/**
	 * The parts of the screen a finger can use, in reading order (top to bottom, left to right):
	 * { float[] rect (x, y, w, h, canvas units), String text }. Set after draw; only what shows.
	 */
	public List<Object[]> speakNodes() {
		List<Object[]> out = new ArrayList<Object[]>();
		if (cw <= 0) return out;
		say(out, btnMenu, Tr.t("Menu: settings", "Meniu: setări"));
		if (btnNav[2] > 0) say(out, btnNav, Tr.t("Navigation, to the nearest towns, with the compass", "Navigare, spre cele mai apropiate localități, cu busola"));
		if (btnTowns[2] > 0) say(out, btnTowns, Tr.t("Towns, opens the list", "Localități, deschide lista"));
		if (city != null || parcel != null) say(out, cityArea, (parcel != null ? Tr.t("Parcel: ", "Parcela: ") : Tr.t("Town: ", "Localitatea: ")) + place());
		if (updArea[2] > 0 && fetched > 0) {
			Calendar cal = Zone.now();
			cal.setTimeInMillis(fetched);
			say(out, updArea, T.updated + " " + Texts.clock(String.format("%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)), clk12)
					+ ". " + Tr.t("Tap to refresh.", "Atinge pentru reîmprospătare."));
		}
		if (quakeArea[2] > 0) say(out, quakeArea, Tr.t("Earthquake today. Opens the Earthquakes page.", "Cutremur azi. Deschide pagina Cutremure."));
		boolean page = !statsOn && !quakeOn;
		if (page && alerts.area[2] > 0)
			for (int k = 0; k < alertCount(); k++) {
				float[] r = alertRect(k);
				if (!visible(r, alerts)) continue;
				say(out, r, words(alertInfo(k), 2));
			}
		if (page && w != null && nowArea[2] > 0) {
			StringBuilder b = new StringBuilder();
			b.append(Tr.t("Temperature now ", "Temperatura acum ")).append(t(w.temp)).append(unitF ? " °F" : Tr.t(" degrees", " grade"));
			b.append(", ").append(T.describe(w.code, w.isDay)[1]);
			if (!Double.isNaN(w.feels)) b.append(". ").append(feelsText());
			if (!Double.isNaN(w.tmax) && !Double.isNaN(w.tmin)) b.append(". ").append(T.hi).append(" ").append(t(w.tmax)).append("°, ").append(T.lo).append(" ").append(t(w.tmin)).append("°");
			say(out, nowArea, b.toString());
		}
		if (page && wxArea[2] > 0) {
			// v2.170: the weather map's buttons (only where the page shows them).
			String[] nm = { Tr.t("Clouds", "Nori"), Tr.t("Temperatures", "Temperaturi"), wxRainName() };
			float[] pa = pageS.area;
			if (wxMe[2] > 0 && pa[2] > 0 && wxMe[1] >= pa[1] && wxMe[1] + wxMe[3] <= pa[1] + pa[3])
				say(out, wxMe, wxOnMe ? Tr.t("Weather map: centred on your position; tap to centre on the town", "Harta meteo: centrată pe poziția ta; atinge pentru a o centra pe localitate")
						: Tr.t("Weather map: centre on my position", "Harta meteo: centrează pe poziția mea"));
			// v2.280: the layer column's rows.
			String[] bn = { Tr.t("Hide the map's buttons", "Ascunde butoanele hărții"), Tr.t("Satellite view", "Vedere din satelit"), Tr.t("Map view", "Vedere hartă"), nm[0], nm[1], nm[2], Tr.t("Show the map's buttons", "Arată butoanele hărții") };
			for (int i = 0; i < wxBox.length; i++) {
				float[] b = wxBox[i];
				if (b[2] <= 0 || pa[2] <= 0 || b[1] < pa[1] || b[1] + b[3] > pa[1] + pa[3]) continue;
				int k = wxBoxKind[i];
				boolean on = k == WB_SAT ? wxStyle == 1 : k == WB_MAP ? wxStyle == 0 : k == WB_CLOUD ? wxLayer == 1 : k == WB_TEMP ? wxLayer == 2 : k == WB_RAIN && wxLayer == 3;
				say(out, b, Tr.t("Weather map: ", "Harta meteo: ") + bn[k] + (on ? Tr.t(", on", ", pornit") : k == WB_RAIN && !wxRain ? (wxSnow() ? Tr.t(", no snow near now", ", nu ninge în zonă acum") : Tr.t(", no rain near now", ", nu plouă în zonă acum")) : ""));
			}
			// v2.180: the play button of the hours.
			if (wxPlay[2] > 0 && pa[2] > 0 && wxPlay[1] >= pa[1] && wxPlay[1] + wxPlay[3] <= pa[1] + pa[3])
				say(out, wxPlay, wxPlaying ? Tr.t("Weather map: stop the hours", "Harta meteo: oprește orele") : Tr.t("Weather map: play the hours before and after now", "Harta meteo: redă orele dinainte și de după acum"));
		}
		if (page && w != null) {
			if (precipArea[2] > 0 && visible(precipArea, hours))
				say(out, precipArea, Tr.t("Rain chance by hour. Tap for the details.", "Probabilitatea de ploaie pe ore. Atinge pentru detalii."));
			if (!farmer || parcel == null)
				for (float[] b : hourHits) if ((int) b[0] >= 1) {
					float[] r = { b[1], b[2], b[3], b[4] };
					if (visible(r, hours)) say(out, r, words(townHourInfo((int) b[0]), 1));
				}
			for (float[] b : dayHits) {
				float[] r = { b[1], b[2], b[3], b[4] };
				if (visible(r, days)) say(out, r, words(dayInfo((int) b[0]), 0));
			}
			for (float[] b : infoHits) {
				float[] r = { b[1], b[2], b[3], b[4] };
				if (b.length > 5 || visible(r, info) || visible(r, grid)) say(out, r, words(boxInfo((int) b[0]), 1));
			}
		}
		say(out, btnCity, Tr.t("Choose the town", "Alege localitatea"));
		say(out, btnLocate, (autoLoc ? Tr.t("Location on", "Localizare pornită") : Tr.t("Location off", "Localizare oprită")) + ". " + Tr.t("Tap to change.", "Atinge pentru a schimba."));
		say(out, btnBright, Tr.t("Brightness", "Luminozitate"));
		if (hasLight) say(out, btnSensor, (sensorTheme ? Tr.t("Automatic theme on", "Temă automată pornită") : Tr.t("Automatic theme off", "Temă automată oprită")) + ". " + Tr.t("Tap to change.", "Atinge pentru a schimba."));
		if (btnFarm[2] > 0) say(out, btnFarm, Tr.t("Farmer mode", "Mod Fermier"));
		if (helpArea[2] > 0) say(out, helpArea, Tr.t("Help for this screen", "Ajutor pentru acest ecran"));
		if (batt >= 0 && battArea[2] > 0) say(out, battArea, Tr.t("Battery ", "Baterie ") + batt + "%" + (charging ? ", " + T.charging : ""));
		return out;
	}

	/** Adds R with TEXT when R is on the screen. */
	private void say(List<Object[]> out, float[] r, String text) {
		if (r == null || r.length < 4 || r[2] <= 0 || r[3] <= 0 || text == null || text.trim().length() == 0) return;
		float cx = r[0] + r[2] / 2, cy = r[1] + r[3] / 2;
		if (cx < 0 || cx > cw || cy < 0 || cy > ch0) return;
		out.add(new Object[] { new float[] { r[0], r[1], r[2], r[3] }, text.trim() });
	}

	/** Is R's middle inside the row ST (when the row is drawn)? */
	private static boolean visible(float[] r, Strip st) {
		if (st.area[2] <= 0) return true;
		float cx = r[0] + r[2] / 2, cy = r[1] + r[3] / 2;
		return cx >= st.area[0] && cx <= st.area[0] + st.area[2] && cy >= st.area[1] - 4 && cy <= st.area[1] + st.area[3] + 4;
	}

	/** The title, the value and up to MORE lines of a bubble's rows, as one sentence. */
	private String words(List<String[]> rows, int more) {
		StringBuilder b = new StringBuilder();
		String pl = " · " + place();
		int head = 0;
		for (String[] r : rows) {
			if (r.length < 2 || r[1] == null || r[1].length() == 0) continue;
			String k = r[0], v = r[1].replace("\n", ". ").trim();
			if (k.equals("title") && v.endsWith(pl)) v = v.substring(0, v.length() - pl.length());
			if (k.equals("s") || k.equals("img") || k.equals("map") || (k.equals("h") && head++ > 0)) continue;
			if (v.startsWith(Tr.t("Values: being updated", "Valori: în curs de actualizare"))) continue;
			// The long explanations stay in the bubble (a double tap opens it).
			if (!k.equals("title") && !k.equals("V") && !k.equals("v") && !k.equals("h") && (v.length() > 90 || more-- <= 0)) continue;
			if (b.length() > 0) b.append(". ");
			b.append(v);
		}
		return b.toString().replace(" · ", ", ").replace("..", ".");
	}
}
