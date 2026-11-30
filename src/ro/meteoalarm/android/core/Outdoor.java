package ro.meteoalarm.android.core;

/**
 * v2.240 (Viorel 2026-11-30, inventar §12, ideas from Nimbus rewritten here): the best two hours to
 * be outside (12.2, from the hourly forecast: rain, temperature, wind, storms) and the biometeo notes
 * (12.5: sudden changes of pressure or temperature), always with the word "orientativ".
 */
public final class Outdoor {
	private Outdoor() {}

	/** How unpleasant tile hour K is (lower is better); +inf for none. */
	static double cost(Weather w, int k) {
		if (k >= w.tileTemp.length || k >= w.tileProb.length || k >= w.tileCode.length) return Double.POSITIVE_INFINITY;
		double t = w.tileTemp[k];
		if (Double.isNaN(t)) return Double.POSITIVE_INFINITY;
		double c = w.tileProb[k];
		c += Math.max(0, Math.abs(t - 20) - 4) * 3;
		double wind = k < w.tileWind.length ? w.tileWind[k] : Double.NaN;
		if (!Double.isNaN(wind)) c += Math.max(0, wind - 20) * 1.5;
		int code = w.tileCode[k];
		if (code >= 51) c += 40;
		if (code >= 95) c += 100;
		if (k < w.tileAmt.length) c += w.tileAmt[k] * 20;
		return c;
	}

	/**
	 * The best two daylight hours in the next 16: {first tile hour, end tile hour (exclusive)}, or
	 * null when there is no daylight window or every one is poor (rain, storm, frost, heat).
	 */
	public static int[] best(Weather w) {
		int n = Math.min(16, w.tileHours.size());
		int bk = -1;
		double bc = Double.POSITIVE_INFINITY;
		for (int k = 1; k + 1 < n; k++) {
			if (k >= w.tileDay.length || k + 1 >= w.tileDay.length || !w.tileDay[k] || !w.tileDay[k + 1]) continue;
			double c = cost(w, k) + cost(w, k + 1);
			if (c < bc) {
				bc = c;
				bk = k;
			}
		}
		return bk < 0 || bc > 140 ? null : new int[] { bk, bk + 2 };
	}

	/** "14:00–16:00 · 18° · 10%" for window B (or null). */
	public static String bestText(Weather w, int[] b, boolean clk12, boolean unitF) {
		if (b == null) return null;
		String a = w.tileHours.get(b[0]), e = b[1] < w.tileHours.size() ? w.tileHours.get(b[1]) : "";
		double t = (w.tileTemp[b[0]] + w.tileTemp[b[0] + 1]) / 2;
		long tv = Math.round(unitF ? t * 9 / 5 + 32 : t);
		int pr = Math.max(w.tileProb[b[0]], w.tileProb[b[0] + 1]);
		return Texts.clock(a, clk12) + (e.length() > 0 ? "–" + Texts.clock(e, clk12) : "") + " · " + tv + "° · " + pr + "%";
	}

	/**
	 * v2.240 (12.5): a careful note when the pressure changes fast (3 hPa or more in the last hours)
	 * or tomorrow's high differs from today's by 8° or more; null when nothing stands out.
	 */
	public static String bio(Weather w) {
		StringBuilder b = new StringBuilder();
		if (!Double.isNaN(w.pressTrend) && Math.abs(w.pressTrend) >= 3)
			b.append(w.pressTrend < 0 ? Tr.t("The pressure is falling fast", "Presiunea scade rapid") : Tr.t("The pressure is rising fast", "Presiunea crește rapid"));
		if (w.dayHi.size() > 1 && w.dayHi.get(0) != null && w.dayHi.get(1) != null && !Double.isNaN(w.dayHi.get(0)) && !Double.isNaN(w.dayHi.get(1))
				&& Math.abs(w.dayHi.get(1) - w.dayHi.get(0)) >= 8) {
			if (b.length() > 0) b.append("; ");
			b.append(w.dayHi.get(1) < w.dayHi.get(0) ? Tr.t("tomorrow is much colder", "mâine e mult mai frig") : Tr.t("tomorrow is much warmer", "mâine e mult mai cald"));
		}
		if (b.length() == 0) return null;
		return b + ". " + Tr.t("Sensitive people may feel it (headache, tiredness, joint pain). For guidance only, not medical advice.",
				"Persoanele sensibile o pot resimți (dureri de cap, oboseală, dureri articulare). Orientativ, nu e un sfat medical.");
	}
}
