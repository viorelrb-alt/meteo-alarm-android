package ro.meteoalarm.android.core;

/**
 * v2.350 (farmer plan, phase 3): the "Today" line of a parcel: spraying · fungal risk · water · pre-harvest interval, put
 * together from the calculations the app already has. Its level is the worst of its parts (0 green, 1 yellow, 2 red,
 * -1 no weather data).
 */
public final class ParcelToday {
	public final String text;
	public final int level;

	private ParcelToday(String text, int level) {
		this.text = text;
		this.level = level;
	}

	/**
	 * D the parcel's weather (may be null), I the hour now in it, TODAY "yyyy-MM-dd", DISEASE the crop's disease (null:
	 * no risk shown), CROP its crop when there is one rule for all of it (null: the generic rule), IRRIG the mm of irrigation in the last 7 days, PHI_UNTIL the date already written out ("" none).
	 */
	public static ParcelToday of(Farm.Data d, int i, String today, String disease, Agro.Crop crop, double irrig, String phiUntil, boolean clk12) {
		String head = Tr.t("Today: ", "Azi: ");
		if (d == null || i < 0 || !d.has(i)) return new ParcelToday(head + Tr.t("no weather data", "fără date meteo"), -1);
		StringBuilder b = new StringBuilder();
		int level = -1;

		// Spraying: the best window of the next 24 hours.
		boolean known = false;
		// with under 6 hours of forecast left (an old download) nothing is said about spraying
		if (d.size() - i >= 6) for (int j = i; j < Math.min(d.size(), i + 24) && !known; j++) known = Agro.score(d, j) >= 0;
		if (known) {
			int[] w = Agro.window(d, i, 24);
			if (w == null) {
				add(b, Tr.t("No spray window in 24 h", "Fără fereastră de stropire în 24 h"));
				level = 2;
			} else {
				int lv = Agro.level(w[2]);
				int end = Math.min(d.size() - 1, w[1]);
				String hours;
				// a window as long as the whole day would read "01:00–01:00"
				if (w[1] - w[0] >= 23) hours = Tr.t("all of the next 24 h", "în toate următoarele 24 h");
				else {
					boolean later = !d.dateOf(w[0]).equals(today);
					hours = (later ? Tr.t("tomorrow ", "mâine ") : "") + Texts.clock(d.hourOf(w[0]), clk12) + "–"
							+ (d.dateOf(end).equals(d.dateOf(w[0])) || later ? "" : Tr.t("tomorrow ", "mâine ")) + Texts.clock(Agro.windowEnd(d, w), clk12);
				}
				add(b, (lv == 0 ? Tr.t("Spray good {1}", "Stropire bună {1}") : Tr.t("Spray only with care {1}", "Stropire doar cu grijă {1}")).replace("{1}", hours));
				level = Math.max(level, lv);
			}
		}

		// Fungal risk of the next 48 hours.
		if (disease != null) {
			int pc = Agro.diseasePct(crop, d, i, 48, Agro.fungalRun(d, i, 48));
			if (pc >= 30) {
				// only Romanian and English write a disease's name in lower case inside a sentence (German nouns do not)
				String name = Tr.ro() || Tr.english() ? disease.toLowerCase(java.util.Locale.ROOT) : disease;
				add(b, (pc >= 60 ? Tr.t("high {1} risk", "risc ridicat de {1}") : Tr.t("medium {1} risk", "risc mediu de {1}")).replace("{1}", name));
				level = Math.max(level, pc >= 60 ? 2 : 1);
			} else if (level < 0) level = 0;
		}

		// Water: rain (and irrigation) minus evaporation, 7 days; the limits of the Statistics page.
		double bal = Farm.waterBalance(d, today, 7)[2] + irrig;
		if (!Double.isNaN(bal)) {
			int lv = bal >= -5 ? 0 : bal >= -15 ? 1 : 2;
			add(b, lv == 0 ? Tr.t("water OK", "apă OK") : lv == 1 ? Tr.t("slight water deficit", "deficit ușor de apă") : Tr.t("water deficit, irrigate", "deficit de apă, irigă"));
			level = Math.max(level, lv);
		}

		if (phiUntil.length() > 0) {
			add(b, Tr.t("PHI until {1}", "PHI până la {1}").replace("{1}", phiUntil));
			level = Math.max(level, 1);
		}
		if (b.length() == 0) return new ParcelToday(head + Tr.t("no weather data", "fără date meteo"), -1);
		return new ParcelToday(head + b, level);
	}

	private static void add(StringBuilder b, String s) {
		b.append(b.length() > 0 ? " · " : "").append(s);
	}
}
