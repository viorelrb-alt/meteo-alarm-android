package ro.meteoalarm.android.core;

/**
 * v3.021: the official Romanian correction grid for Stereo 70 (RomGEO, CC BY-ND 4.0), read from the
 * data file as published (assets/geo/rom_grid3d_latest.json, not changed). The calculation is our own:
 * bicubic interpolation of the east and north shifts, one point every 11 km.
 */
public final class RomGrid {
	public final String version;
	final double mine, minn, stepe, stepn, tE, tN, dm, rz;
	private final int cols, rows;
	private final double[][] east, north;

	public RomGrid(String json) {
		int p = json.indexOf("\"params\"");
		int v = json.indexOf("\"version\"", p);
		version = json.substring(json.indexOf('"', json.indexOf(':', v)) + 1, json.indexOf('"', json.indexOf('"', json.indexOf(':', v)) + 1));
		int h = json.indexOf("\"os_st70\"", p);
		tE = number(json, "tE", h);
		tN = number(json, "tN", h);
		dm = number(json, "dm", h);
		rz = number(json, "Rz", h);
		int g = json.indexOf("\"geodetic_shifts\":", json.indexOf("\"grids\""));
		mine = number(json, "mine", g);
		minn = number(json, "minn", g);
		stepe = number(json, "stepe", g);
		stepn = number(json, "stepn", g);
		cols = (int) number(json, "ncols", g);
		rows = (int) number(json, "nrows", g);
		east = new double[rows][cols];
		north = new double[rows][cols];
		int[] at = { json.indexOf('[', json.indexOf("\"grid\":", g)) };
		for (int k = 0; k < 2; k++) {
			double[][] m = k == 0 ? east : north;
			for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) m[r][c] = next(json, at);
		}
	}

	private static double number(String s, String key, int from) {
		int[] at = { s.indexOf(':', s.indexOf("\"" + key + "\"", from)) };
		return next(s, at);
	}

	/** The next number (or NaN) after at[0]; at[0] moves past it. */
	private static double next(String s, int[] at) {
		int i = at[0];
		while (i < s.length()) {
			char c = s.charAt(i);
			if (c == '-' || c == 'N' || c >= '0' && c <= '9') break;
			i++;
		}
		if (s.charAt(i) == 'N') {
			at[0] = i + 3;
			return Double.NaN;
		}
		int j = i + 1;
		while (j < s.length() && "0123456789.eE+-".indexOf(s.charAt(j)) >= 0) j++;
		at[0] = j;
		return Double.parseDouble(s.substring(i, j));
	}

	/** The east and north shifts at (E, N); null outside the grid. */
	double[] shift(double e, double n) {
		double ox = (e - mine) / stepe, oy = (n - minn) / stepn;
		int cx = (int) Math.floor(ox), cy = (int) Math.floor(oy);
		if (cx < 1 || cy < 1 || cx + 2 >= cols || cy + 2 >= rows) return null;
		double de = bicubic(east, cx, cy, ox - cx, oy - cy), dn = bicubic(north, cx, cy, ox - cx, oy - cy);
		return Double.isNaN(de) || Double.isNaN(dn) ? null : new double[] { de, dn };
	}

	/** The surface of the cell from its 4 corners and their one-sided and central slopes, as published. */
	private static double bicubic(double[][] m, int cx, int cy, double x, double y) {
		double[] a = new double[17];
		for (int r = 0; r < 4; r++) for (int c = 0; c < 4; c++) a[r * 4 + c + 1] = m[cy - 1 + r][cx - 1 + c];
		double f1 = a[6], f2 = a[7], f3 = a[10], f4 = a[11];
		double f5 = (-a[8] + 4 * a[7] - 3 * a[6]) / 2, f6 = (3 * a[7] - 4 * a[6] + a[5]) / 2;
		double f7 = (-a[12] + 4 * a[11] - 3 * a[10]) / 2, f8 = (3 * a[11] - 4 * a[10] + a[9]) / 2;
		double f9 = (-a[14] + 4 * a[10] - 3 * a[6]) / 2, f10 = (-a[15] + 4 * a[11] - 3 * a[7]) / 2;
		double f11 = (3 * a[10] - 4 * a[6] + a[2]) / 2, f12 = (3 * a[11] - 4 * a[7] + a[3]) / 2;
		double f13 = ((a[1] + a[11]) - (a[3] + a[9])) / 4, f14 = ((a[2] + a[12]) - (a[4] + a[10])) / 4;
		double f15 = ((a[5] + a[15]) - (a[7] + a[13])) / 4, f16 = ((a[6] + a[16]) - (a[8] + a[14])) / 4;
		double x2 = x * x, x3 = x2 * x, y2 = y * y, y3 = y2 * y;
		return f1 + f5 * x
				+ (-3 * f1 + 3 * f2 - 2 * f5 - f6) * x2
				+ (2 * f1 - 2 * f2 + f5 + f6) * x3
				+ f9 * y
				+ f13 * x * y
				+ (-3 * f9 + 3 * f10 - 2 * f13 - f14) * x2 * y
				+ (2 * f9 - 2 * f10 + f13 + f14) * x3 * y
				+ (-3 * f1 + 3 * f3 - 2 * f9 - f11) * y2
				+ (-3 * f5 + 3 * f7 - 2 * f13 - f15) * x * y2
				+ (9 * f1 - 9 * f2 - 9 * f3 + 9 * f4 + 6 * f5 + 3 * f6 - 6 * f7 - 3 * f8 + 6 * f9 - 6 * f10 + 3 * f11 - 3 * f12 + 4 * f13 + 2 * f14 + 2 * f15 + f16) * x2 * y2
				+ (-6 * f1 + 6 * f2 + 6 * f3 - 6 * f4 - 3 * f5 - 3 * f6 + 3 * f7 + 3 * f8 - 4 * f9 + 4 * f10 - 2 * f11 + 2 * f12 - 2 * f13 - 2 * f14 - f15 - f16) * x3 * y2
				+ (2 * f1 - 2 * f3 + f9 + f11) * y3
				+ (2 * f5 - 2 * f7 + f13 + f15) * x * y3
				+ (-6 * f1 + 6 * f2 + 6 * f3 - 6 * f4 - 4 * f5 - 2 * f6 + 4 * f7 + 2 * f8 - 3 * f9 + 3 * f10 - 3 * f11 + 3 * f12 - 2 * f13 - f14 - 2 * f15 - f16) * x2 * y3
				+ (4 * f1 - 4 * f2 - 4 * f3 + 4 * f4 + 2 * f5 + 2 * f6 - 2 * f7 - 2 * f8 + 2 * f9 - 2 * f10 + 2 * f11 - 2 * f12 + f13 + f14 + f15 + f16) * x3 * y3;
	}
}
