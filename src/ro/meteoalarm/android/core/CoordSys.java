package ro.meteoalarm.android.core;

/**
 * v3.021 (Viorel 28.12): the systems coordinates are written in, converted on the phone, without
 * internet. A system is a map projection on an ellipsoid plus the shift of its datum from WGS 84
 * (3 or 7 numbers); Stereo 70 can also use the official correction grid (RomGrid). Parameters:
 * the EPSG registry. Inputs and outputs of the phone's side are WGS 84 degrees (ETRS89 is taken
 * as the same: they differ by less than a metre).
 */
public final class CoordSys {
	static final int TM = 0, LCC = 1, STEREA = 2, SOMERC = 3, KROVAK = 4;

	private static final double WGS_A = 6378137, WGS_RF = 298.257223563;
	private static final double USFT = 1200.0 / 3937.0;

	/** The EPSG code, as text in the preferences. */
	public final int code;
	/** The name shown ("Stereo 70"). */
	public final String name;
	/** The country it belongs to ("ro", "us"...; "" everywhere). */
	public final String country;
	/** How close the conversion comes to the official one, in metres (for the note on screen). */
	public final double accuracy;
	/** True: the surveyors there write X = north, Y = east. */
	public final boolean northFirst;
	/** Metres in one unit of the system (1, or the US survey foot). */
	public final double unit;

	private final int kind;
	private final double a, f, e, lat0, lon0, k0, x0, y0, sp1, sp2;
	private final double[] shift;
	/** True: the rotations are "coordinate frame" (the other sign of "position vector"). */
	private final boolean frame;

	private CoordSys(int code, String name, String country, double accuracy, boolean northFirst, double unit, int kind, double a, double rf,
			double lat0, double lon0, double k0, double x0, double y0, double sp1, double sp2, double[] shift, boolean frame) {
		this.code = code;
		this.name = name;
		this.country = country;
		this.accuracy = accuracy;
		this.northFirst = northFirst;
		this.unit = unit;
		this.kind = kind;
		this.a = a;
		this.f = 1 / rf;
		this.e = Math.sqrt(f * (2 - f));
		this.lat0 = Math.toRadians(lat0);
		this.lon0 = Math.toRadians(lon0);
		this.k0 = k0;
		this.x0 = x0;
		this.y0 = y0;
		this.sp1 = Math.toRadians(sp1);
		this.sp2 = Math.toRadians(sp2);
		this.shift = shift;
		this.frame = frame;
	}

	private static final double GRS80 = 298.257222101, BESSEL = 299.1528128, KRASS = 298.3;
	private static final double BA = 6377397.155, GA = 6378137;

	private static CoordSys tm(int code, String name, String cc, double acc, double lat0, double lon0, double k0, double x0, double y0, double a, double rf, double[] shift, boolean frame) {
		return new CoordSys(code, name, cc, acc, false, 1, TM, a, rf, lat0, lon0, k0, x0, y0, 0, 0, shift, frame);
	}

	private static CoordSys lcc(int code, String name, String cc, double acc, double lat0, double lon0, double sp1, double sp2, double x0, double y0) {
		return new CoordSys(code, name, cc, acc, false, 1, LCC, GA, GRS80, lat0, lon0, 1, x0, y0, sp1, sp2, null, false);
	}

	/** Romania's Stereo 70 (EPSG:3844); X = north. */
	public static final CoordSys STEREO70 = new CoordSys(3844, "Stereo 70", "ro", 3, true, 1, STEREA, 6378245, KRASS,
			46, 25, 0.99975, 500000, 500000, 0, 0, new double[] { 2.329, -147.042, -92.08, 0.309, -0.325, -0.497, 5.69 }, true);

	/** The national systems confirmed from the sources (the others keep the GPS degrees and UTM). */
	public static final CoordSys[] NATIONAL = {
			STEREO70,
			lcc(2154, "Lambert-93", "fr", 1, 46.5, 3, 49, 44, 700000, 6600000),
			lcc(3812, "Lambert 2008", "be", 1, 50.797815, 4.35921583333333, 49.8333333333333, 51.1666666666667, 649328, 665262),
			new CoordSys(28992, "RD New", "nl", 1, false, 1, STEREA, BA, BESSEL, 52.1561605555556, 5.38763888888889, 0.9999079, 155000, 463000, 0, 0,
					new double[] { 565.4171, 50.3319, 465.5524, 0.398957388243134, -0.343987817378283, 1.87740163998045, 4.0725 }, true),
			new CoordSys(2056, "LV95", "ch", 1, false, 1, SOMERC, BA, BESSEL, 46.9524055555556, 7.43958333333333, 1, 2600000, 1200000, 0, 0,
					new double[] { 674.374, 15.056, 405.346 }, false),
			tm(27700, "British National Grid", "gb", 2, 49, -2, 0.9996012717, 400000, -100000, 6377563.396, 299.3249646,
					new double[] { 446.448, -125.157, 542.06, 0.15, 0.247, 0.842, -20.489 }, false),
			new CoordSys(23700, "EOV", "hu", 1, false, 1, SOMERC, 6378160, 298.247167427, 47.1443937222222, 19.0485717777778, 0.99993, 650000, 200000, 0, 0,
					new double[] { 52.17, -71.82, -14.9 }, false),
			tm(2100, "Greek Grid", "gr", 1, 0, 24, 0.9996, 500000, 0, GA, GRS80, new double[] { -199.87, 74.79, 246.62 }, false),
			tm(2180, "PUWG 1992", "pl", 1, 0, 19, 0.9993, 500000, -5300000, GA, GRS80, null, false),
			krovak(5514, "cz", new double[] { 570.8, 85.7, 462.8, 4.998, 1.587, 5.261, 3.56 }),
			// Slovakia uses the same projection with its own shift (the registry's code 5514 too).
			krovak(5513, "sk", new double[] { 485.0, 169.5, 483.8, 7.786, 4.398, 4.103, 0 }),
			tm(3765, "HTRS96/TM", "hr", 1, 0, 16.5, 0.9999, 500000, 0, GA, GRS80, null, false),
			lcc(7801, "BGS2005 / CCS2005", "bg", 1, 42.6678756833333, 25.5, 42, 43.3333333333333, 500000, 4725824.3591),
			tm(4026, "MOLDREF99", "md", 1, 0, 28.4, 0.99994, 200000, -5000000, GA, GRS80, null, false),
			lcc(3301, "L-EST97", "ee", 1, 57.5175539305556, 24, 59.3333333333333, 58, 500000, 6375000),
			tm(3006, "SWEREF 99 TM", "se", 1, 0, 15, 0.9996, 500000, 0, GA, GRS80, null, false),
			mgi(31254, "MGI GK West", 10.3333333333333),
			mgi(31255, "MGI GK Central", 13.3333333333333),
			mgi(31256, "MGI GK East", 16.3333333333333),
	};

	private static CoordSys krovak(int code, String cc, double[] shift) {
		return new CoordSys(code, "S-JTSK / Krovak", cc, 1, false, 1, KROVAK, BA, BESSEL, 49.5, 24.8333333333333, 0.9999, 0, 0, 0, 0, shift, false);
	}

	private static CoordSys mgi(int code, String name, double lon0) {
		return tm(code, name, "at", 2, 0, lon0, 1, 0, -5000000, BA, BESSEL, new double[] { 577.326, 90.129, 463.919, 5.137, 1.474, 5.297, 2.4232 }, false);
	}

	/** UTM zone Z (north): on WGS 84 (code 32600 + Z). */
	public static CoordSys utm(int z) {
		return tm(32600 + z, "UTM " + z + "N", "", 1, 0, z * 6 - 183, 0.9996, 500000, 0, WGS_A, WGS_RF, null, false);
	}

	public static int zoneOf(double lon) {
		return Math.max(1, Math.min(60, (int) Math.floor((lon + 180) / 6) + 1));
	}

	/**
	 * A US State Plane zone from its line in assets/stateplane.txt
	 * ("code|name|proj|lat0|lon0|k0|x0|y0|sp1|sp2|latMin|latMax|lonMin|lonMax"), in metres or in
	 * feet (code + 100000): US survey feet, international feet in the states whose law says so.
	 */
	public static CoordSys statePlane(String line, boolean feet) {
		String[] p = line.split("\\|");
		int code = Integer.parseInt(p[0]) + (feet ? 100000 : 0);
		double ft = p[1].matches("(Arizona|Michigan|Montana|North Dakota|Oregon|South Carolina|Utah).*") ? 0.3048 : USFT;
		return new CoordSys(code, p[1] + (feet ? " (ft)" : " (m)"), "us", 2, false, feet ? ft : 1, p[2].equals("lcc") ? LCC : TM, GA, GRS80,
				d(p[3]), d(p[4]), d(p[5]), d(p[6]), d(p[7]), d(p[8]), d(p[9]), null, false);
	}

	private static double d(String s) {
		return Double.parseDouble(s);
	}

	/** The official Romanian grid; set once by the app (null: the registry's 7 numbers, about 3 m). */
	public static RomGrid romGrid;

	/** Stereo 70 on ETRS89, the projection the grid's corrections start from. */
	private static final CoordSys RO_GRID = new CoordSys(3844, "Stereo 70", "ro", 1, true, 1, STEREA, GA, GRS80,
			46, 25, 0.99975, 500000, 500000, 0, 0, null, false);

	/** True: this point is converted with the official grid. */
	public boolean gridAt(double la, double lo) {
		return code == 3844 && romGrid != null && gridXY(la, lo) != null;
	}

	private static double[] gridXY(double la, double lo) {
		RomGrid g = romGrid;
		double[] p = RO_GRID.project(Math.toRadians(la), Math.toRadians(lo));
		double[] h = similar(p[0], p[1], g.tE, g.tN, g.dm, g.rz);
		double[] d = g.shift(h[0], h[1]);
		return d == null ? null : new double[] { h[0] + d[0], h[1] + d[1] };
	}

	private static double[] gridLatLon(double e, double n) {
		RomGrid g = romGrid;
		double[] d = g.shift(e, n);
		if (d == null) return null;
		double[] h = similar(e - d[0], n - d[1], -g.tE, -g.tN, -g.dm, -g.rz);
		double[] p = RO_GRID.unproject(h[0], h[1]);
		return new double[] { Math.toDegrees(p[0]), Math.toDegrees(p[1]) };
	}

	/** The plane similarity of the official method: shift, scale (ppm) and rotation (seconds). */
	private static double[] similar(double e, double n, double tE, double tN, double dm, double rz) {
		double m = 1 + dm * 1e-6, r = Math.toRadians(rz / 3600);
		return new double[] { e * m * Math.cos(r) - n * m * Math.sin(r) + tE, n * m * Math.cos(r) + e * m * Math.sin(r) + tN };
	}

	/** East and north (in the system's unit) of the WGS 84 point LA, LO. */
	public double[] toXY(double la, double lo) {
		if (code == 3844 && romGrid != null) {
			double[] r = gridXY(la, lo);
			if (r != null) return r;
		}
		double[] g = shift == null ? new double[] { Math.toRadians(la), Math.toRadians(lo) } : datum(Math.toRadians(la), Math.toRadians(lo), true);
		double[] en = project(g[0], g[1]);
		return new double[] { en[0] / unit, en[1] / unit };
	}

	/** WGS 84 latitude and longitude of the point at EAST, NORTH (in the system's unit). */
	public double[] toLatLon(double east, double north) {
		if (code == 3844 && romGrid != null) {
			double[] r = gridLatLon(east, north);
			if (r != null) return r;
		}
		double[] g = unproject(east * unit, north * unit);
		if (shift != null) g = datum(g[0], g[1], false);
		return new double[] { Math.toDegrees(g[0]), Math.toDegrees(g[1]) };
	}

	// --- The datum --------------------------------------------------------------------------------

	/** TO: WGS 84 to this datum; else back. The height is taken as 0. */
	private double[] datum(double phi, double lam, boolean to) {
		double sa = to ? WGS_A : a, sf = to ? 1 / WGS_RF : f, da = to ? a : WGS_A, df = to ? f : 1 / WGS_RF;
		double se2 = sf * (2 - sf), n = sa / Math.sqrt(1 - se2 * Math.sin(phi) * Math.sin(phi));
		double x = n * Math.cos(phi) * Math.cos(lam), y = n * Math.cos(phi) * Math.sin(lam), z = n * (1 - se2) * Math.sin(phi);
		double tx = shift[0], ty = shift[1], tz = shift[2], rx = 0, ry = 0, rz = 0, s = 0;
		if (shift.length == 7) {
			double sec = Math.PI / 648000 * (frame ? -1 : 1);
			rx = shift[3] * sec;
			ry = shift[4] * sec;
			rz = shift[5] * sec;
			s = shift[6] * 1e-6;
		}
		double X, Y, Z;
		if (!to) {
			X = tx + (1 + s) * (x - rz * y + ry * z);
			Y = ty + (1 + s) * (rz * x + y - rx * z);
			Z = tz + (1 + s) * (-ry * x + rx * y + z);
		} else {
			double u = (x - tx) / (1 + s), v = (y - ty) / (1 + s), w = (z - tz) / (1 + s);
			X = u + rz * v - ry * w;
			Y = -rz * u + v + rx * w;
			Z = ry * u - rx * v + w;
		}
		double de2 = df * (2 - df), p = Math.hypot(X, Y), lat = Math.atan2(Z, p * (1 - de2));
		for (int i = 0; i < 6; i++) {
			double nn = da / Math.sqrt(1 - de2 * Math.sin(lat) * Math.sin(lat));
			lat = Math.atan2(Z + de2 * nn * Math.sin(lat), p);
		}
		return new double[] { lat, Math.atan2(Y, X) };
	}

	// --- The projections ---------------------------------------------------------------------------

	private double[] project(double phi, double lam) {
		switch (kind) {
		case TM:
			return tmFwd(phi, lam);
		case LCC:
			return lccFwd(phi, lam);
		case STEREA:
			return stereaFwd(phi, lam);
		case SOMERC:
			return somercFwd(phi, lam);
		default:
			return krovakFwd(phi, lam);
		}
	}

	private double[] unproject(double x, double y) {
		if (kind == TM) return tmInv(x, y);
		if (kind == LCC) return lccInv(x, y);
		if (kind == STEREA) return stereaInv(x, y);
		// The two others by stepping towards the point (Newton on the forward formulas).
		double phi = kind == KROVAK ? Math.toRadians(49.8) : lat0, lam = kind == KROVAK ? Math.toRadians(17) : lon0;
		for (int i = 0; i < 12; i++) {
			double[] p = project(phi, lam), q = project(phi + 1e-6, lam), r = project(phi, lam + 1e-6);
			double a11 = (q[0] - p[0]) / 1e-6, a12 = (r[0] - p[0]) / 1e-6, a21 = (q[1] - p[1]) / 1e-6, a22 = (r[1] - p[1]) / 1e-6;
			double det = a11 * a22 - a12 * a21, dx = x - p[0], dy = y - p[1];
			if (det == 0) break;
			phi += (dx * a22 - a12 * dy) / det;
			lam += (a11 * dy - dx * a21) / det;
			phi = Math.max(-1.55, Math.min(1.55, phi));
			if (Math.abs(dx) < 1e-4 && Math.abs(dy) < 1e-4) break;
		}
		return new double[] { phi, lam };
	}

	// Transverse Mercator, Krueger's series (third order: millimetres inside a zone).

	private double[] series() {
		double n = f / (2 - f);
		return new double[] { n, a / (1 + n) * (1 + n * n / 4 + n * n * n * n / 64) };
	}

	private double xi0(double n, double r) {
		if (lat0 == 0) return 0;
		double[] p = tmRaw(lat0, 0, n);
		return p[1];
	}

	/** eta, xi of the latitude and the difference of longitude. */
	private double[] tmRaw(double phi, double dl, double n) {
		double s = 2 * Math.sqrt(n) / (1 + n);
		double t = Math.sinh(atanh(Math.sin(phi)) - s * atanh(s * Math.sin(phi)));
		double xi = Math.atan2(t, Math.cos(dl)), eta = atanh(Math.sin(dl) / Math.sqrt(1 + t * t));
		double[] al = { n / 2 - 2 * n * n / 3 + 5 * n * n * n / 16, 13 * n * n / 48 - 3 * n * n * n / 5, 61 * n * n * n / 240 };
		double x = xi, h = eta;
		for (int j = 1; j <= 3; j++) {
			x += al[j - 1] * Math.sin(2 * j * xi) * Math.cosh(2 * j * eta);
			h += al[j - 1] * Math.cos(2 * j * xi) * Math.sinh(2 * j * eta);
		}
		return new double[] { h, x };
	}

	private double[] tmFwd(double phi, double lam) {
		double[] s = series();
		double[] p = tmRaw(phi, lam - lon0, s[0]);
		return new double[] { x0 + k0 * s[1] * p[0], y0 + k0 * s[1] * (p[1] - xi0(s[0], s[1])) };
	}

	private double[] tmInv(double x, double y) {
		double[] s = series();
		double n = s[0], xi = (y - y0) / (k0 * s[1]) + xi0(n, s[1]), eta = (x - x0) / (k0 * s[1]);
		double[] be = { n / 2 - 2 * n * n / 3 + 37 * n * n * n / 96, n * n / 48 + n * n * n / 15, 17 * n * n * n / 480 };
		double[] de = { 2 * n - 2 * n * n / 3 - 2 * n * n * n, 7 * n * n / 3 - 8 * n * n * n / 5, 56 * n * n * n / 15 };
		double xp = xi, ep = eta;
		for (int j = 1; j <= 3; j++) {
			xp -= be[j - 1] * Math.sin(2 * j * xi) * Math.cosh(2 * j * eta);
			ep -= be[j - 1] * Math.cos(2 * j * xi) * Math.sinh(2 * j * eta);
		}
		double chi = Math.asin(Math.sin(xp) / Math.cosh(ep)), phi = chi;
		for (int j = 1; j <= 3; j++) phi += de[j - 1] * Math.sin(2 * j * chi);
		return new double[] { phi, lon0 + Math.atan2(Math.sinh(ep), Math.cos(xp)) };
	}

	private static double atanh(double v) {
		return 0.5 * Math.log((1 + v) / (1 - v));
	}

	// Lambert conformal conic with two standard parallels.

	private double mOf(double phi) {
		return Math.cos(phi) / Math.sqrt(1 - e * e * Math.sin(phi) * Math.sin(phi));
	}

	private double tOf(double phi) {
		return Math.tan(Math.PI / 4 - phi / 2) / Math.pow((1 - e * Math.sin(phi)) / (1 + e * Math.sin(phi)), e / 2);
	}

	private double[] cone() {
		double m1 = mOf(sp1), m2 = mOf(sp2), t1 = tOf(sp1), t2 = tOf(sp2);
		double n = Math.abs(sp1 - sp2) < 1e-9 ? Math.sin(sp1) : (Math.log(m1) - Math.log(m2)) / (Math.log(t1) - Math.log(t2));
		double ff = m1 / (n * Math.pow(t1, n));
		return new double[] { n, ff, a * ff * Math.pow(tOf(lat0), n) };
	}

	private double[] lccFwd(double phi, double lam) {
		double[] c = cone();
		double r = a * c[1] * Math.pow(tOf(phi), c[0]), th = c[0] * (lam - lon0);
		return new double[] { x0 + r * Math.sin(th), y0 + c[2] - r * Math.cos(th) };
	}

	private double[] lccInv(double x, double y) {
		double[] c = cone();
		double dx = x - x0, dy = c[2] - (y - y0), r = Math.signum(c[0]) * Math.hypot(dx, dy);
		double t = Math.pow(r / (a * c[1]), 1 / c[0]), th = Math.atan2(Math.signum(c[0]) * dx, Math.signum(c[0]) * dy);
		double phi = Math.PI / 2 - 2 * Math.atan(t);
		for (int i = 0; i < 8; i++) phi = Math.PI / 2 - 2 * Math.atan(t * Math.pow((1 - e * Math.sin(phi)) / (1 + e * Math.sin(phi)), e / 2));
		return new double[] { phi, th / c[0] + lon0 };
	}

	// Oblique stereographic on the sphere of Gauss.

	private double[] gauss() {
		double s = Math.sin(lat0), c = Math.cos(lat0), e2 = e * e;
		double r = a * Math.sqrt(1 - e2) / (1 - e2 * s * s);
		double n = Math.sqrt(1 + e2 * c * c * c * c / (1 - e2));
		double s1 = (1 + s) / (1 - s), s2 = (1 - e * s) / (1 + e * s);
		double w1 = Math.pow(s1 * Math.pow(s2, e), n);
		double sin = (w1 - 1) / (w1 + 1);
		double cc = (n + s) * (1 - sin) / ((n - s) * (1 + sin));
		double w2 = cc * w1;
		double chi0 = Math.asin((w2 - 1) / (w2 + 1));
		return new double[] { r, n, cc, chi0 };
	}

	private double sphereLat(double phi, double[] g) {
		double s = Math.sin(phi);
		double w = g[2] * Math.pow((1 + s) / (1 - s) * Math.pow((1 - e * s) / (1 + e * s), e), g[1]);
		return Math.asin((w - 1) / (w + 1));
	}

	private double[] stereaFwd(double phi, double lam) {
		double[] g = gauss();
		double chi = sphereLat(phi, g), dl = g[1] * (lam - lon0);
		double beta = 1 + Math.sin(chi) * Math.sin(g[3]) + Math.cos(chi) * Math.cos(g[3]) * Math.cos(dl);
		double east = 2 * g[0] * k0 * Math.cos(chi) * Math.sin(dl) / beta;
		double north = 2 * g[0] * k0 * (Math.sin(chi) * Math.cos(g[3]) - Math.cos(chi) * Math.sin(g[3]) * Math.cos(dl)) / beta;
		return new double[] { x0 + east, y0 + north };
	}

	private double[] stereaInv(double x, double y) {
		double[] g = gauss();
		double east = x - x0, north = y - y0, rk = 2 * g[0] * k0;
		double gg = rk * Math.tan(Math.PI / 4 - g[3] / 2), hh = 2 * rk * Math.tan(g[3]) + gg;
		double i = Math.atan(east / (hh + north)), j = Math.atan(east / (gg - north)) - i;
		double chi = g[3] + 2 * Math.atan((north - east * Math.tan(j / 2)) / rk);
		double dl = j + 2 * i;
		double psi = 0.5 * Math.log((1 + Math.sin(chi)) / (g[2] * (1 - Math.sin(chi)))) / g[1];
		double phi = 2 * Math.atan(Math.exp(psi)) - Math.PI / 2;
		for (int k = 0; k < 10; k++) {
			double s = Math.sin(phi);
			double iso = Math.log(Math.tan(phi / 2 + Math.PI / 4) * Math.pow((1 - e * s) / (1 + e * s), e / 2));
			phi -= (iso - psi) * Math.cos(phi) * (1 - e * e * s * s) / (1 - e * e);
		}
		return new double[] { phi, lon0 + dl / g[1] };
	}

	// The Swiss oblique Mercator (also Hungary's).

	private double[] somercFwd(double phi, double lam) {
		double e2 = e * e, s0 = Math.sin(lat0), c0 = Math.cos(lat0);
		double r = a * Math.sqrt(1 - e2) / (1 - e2 * s0 * s0);
		double al = Math.sqrt(1 + e2 / (1 - e2) * c0 * c0 * c0 * c0);
		double b0 = Math.asin(s0 / al);
		double kk = Math.log(Math.tan(Math.PI / 4 + b0 / 2)) - al * Math.log(Math.tan(Math.PI / 4 + lat0 / 2)) + al * e / 2 * Math.log((1 + e * s0) / (1 - e * s0));
		double s = Math.sin(phi);
		double sa = al * Math.log(Math.tan(Math.PI / 4 + phi / 2)) - al * e / 2 * Math.log((1 + e * s) / (1 - e * s)) + kk;
		double b = 2 * (Math.atan(Math.exp(sa)) - Math.PI / 4), l = al * (lam - lon0);
		double lb = Math.atan2(Math.sin(l), Math.sin(b0) * Math.tan(b) + Math.cos(b0) * Math.cos(l));
		double bb = Math.asin(Math.cos(b0) * Math.sin(b) - Math.sin(b0) * Math.cos(b) * Math.cos(l));
		double sb = Math.sin(bb);
		return new double[] { x0 + r * k0 * lb, y0 + r * k0 / 2 * Math.log((1 + sb) / (1 - sb)) };
	}

	// Krovak, East North (both negative in Czechia and Slovakia).

	private double[] krovakFwd(double phi, double lam) {
		double e2 = e * e, s0 = Math.sin(lat0), c0 = Math.cos(lat0);
		double alphaC = Math.toRadians(30.2881397222222), phiP = Math.toRadians(78.5);
		double bigA = a * Math.sqrt(1 - e2) / (1 - e2 * s0 * s0);
		double b = Math.sqrt(1 + e2 * c0 * c0 * c0 * c0 / (1 - e2));
		double g0 = Math.asin(s0 / b);
		double t0 = Math.tan(Math.PI / 4 + g0 / 2) * Math.pow((1 + e * s0) / (1 - e * s0), e * b / 2) / Math.pow(Math.tan(Math.PI / 4 + lat0 / 2), b);
		double n = Math.sin(phiP), r0 = k0 * bigA / Math.tan(phiP);
		double s = Math.sin(phi);
		double u = 2 * (Math.atan(t0 * Math.pow(Math.tan(phi / 2 + Math.PI / 4), b) / Math.pow((1 + e * s) / (1 - e * s), e * b / 2)) - Math.PI / 4);
		double v = b * (lon0 - lam);
		double t = Math.asin(Math.cos(alphaC) * Math.sin(u) + Math.sin(alphaC) * Math.cos(u) * Math.cos(v));
		double d = Math.asin(Math.cos(u) * Math.sin(v) / Math.cos(t));
		double th = n * d;
		double r = r0 * Math.pow(Math.tan(Math.PI / 4 + phiP / 2), n) / Math.pow(Math.tan(t / 2 + Math.PI / 4), n);
		return new double[] { -r * Math.sin(th), -r * Math.cos(th) };
	}
}
