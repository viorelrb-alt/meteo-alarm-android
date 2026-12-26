import ro.meteoalarm.android.core.*;

/** v2.356: checks the crop coefficient and the soil's reserve on made-up days. Run: tools/check/run.sh. */
public class ReserveCheck {
	static int bad = 0;

	static void expect(String what, double got, double want) {
		boolean ok = Math.abs(got - want) < 0.005;
		System.out.println((ok ? "ok   " : "FAIL ") + what + ": " + String.format(java.util.Locale.US, "%.2f", got) + " (expected " + want + ")");
		if (!ok) bad++;
	}

	/** 45 days from 2026-05-01 (today is the 29th day, 2026-05-29), 4 mm of ET0 a day, dry. */
	static Farm.Data data() {
		Farm.Data d = new Farm.Data();
		int n = 45;
		d.dDate = new String[n];
		d.dMax = new double[n]; d.dMin = new double[n]; d.dRain = new double[n]; d.dEt0 = new double[n];
		for (int k = 0; k < n; k++) {
			d.dDate[k] = Agro.plus("2026-05-01", k);
			d.dMax[k] = 24; d.dMin[k] = 12; d.dRain[k] = 0; d.dEt0[k] = 4;
		}
		return d;
	}

	public static void main(String[] a) {
		expect("kc winter at sowing", Agro.kc(Agro.WINTER, 0), 0.30);
		expect("kc winter at the peak (700)", Agro.kc(Agro.WINTER, 700), 1.15);
		expect("kc winter ripe (2000)", Agro.kc(Agro.WINTER, 2000), 0.40);
		expect("kc spring half way to the peak (187.5 = half of 750 / 2)", Agro.kc(Agro.SPRING, 187.5), 0.75);
		expect("kc unknown crop", Agro.kc(-1, 300), 1);
		expect("kc unknown degree days", Agro.kc(Agro.VEG, Double.NaN), 1);
		// five days by hand: 50 -> +20 rain -4 = 66 -> -4 = 62 -> +25 irrigation -4 = 83 -> +40 rain = 100 (full) -> -4 = 96
		double s = 50;
		double[][] days = { { 20, 0 }, { 0, 0 }, { 0, 25 }, { 40, 0 }, { 0, 0 } };
		double[] want = { 66, 62, 83, 100, 96 };
		for (int k = 0; k < 5; k++) {
			double[] r = Agro.soilStore(s, days[k][0], days[k][1], 4, 1, 100);
			s = r[0];
			expect("day " + (k + 1) + " reserve", r[0], want[k]);
			expect("day " + (k + 1) + " deficit", r[1], 100 - want[k]);
		}
		expect("never under 0", Agro.soilStore(2, 0, 0, 6, 1, 100)[0], 0);
		Farm.Data d = data();
		java.util.Map<String, Double> irr = new java.util.HashMap<String, Double>();
		// no crop: 28 days of 4 mm from 50 -> 0
		expect("28 dry days, no crop", Agro.reserve(d, null, null, "", "2026-05-29", 45, null), 0);
		irr.put("2026-05-29", 20.0);
		expect("20 mm today, no crop: 0 + 20 - 4... clamped from 0", Agro.reserve(d, null, null, "", "2026-05-29", 45, irr), 16);
		irr.put("2026-05-20", 90.0);
		double with = Agro.reserve(d, null, null, "", "2026-05-29", 45, irr);
		irr.put("2026-05-29", 40.0);
		expect("20 mm more today adds 20", Agro.reserve(d, null, null, "", "2026-05-29", 45, irr) - with, 20);
		irr.put("2026-05-29", 500.0);
		expect("never over the cap", Agro.reserve(d, null, null, "", "2026-05-29", 45, irr), 100);
		// with a crop: young maize drinks less than the bare rule
		Agro.Days season = new Agro.Days();
		for (int k = 0; k < d.dDate.length; k++) season.put(d.dDate[k], d.dMax[k], d.dMin[k], 0);
		irr.clear();
		irr.put("2026-05-02", 100.0);
		double none = Agro.reserve(d, season, null, "", "2026-05-29", 45, irr);
		double maize = Agro.reserve(d, season, Agro.crop("maize"), "2026-05-20", "2026-05-29", 45, irr);
		System.out.println("     reserve without crop " + Math.round(none) + " mm, young maize " + Math.round(maize) + " mm");
		if (!(maize > none)) bad++;
		// the farmer's rain measurement replaces the forecast's rain
		season.put("2026-05-29", 24, 12, 30);
		expect("measured 30 mm today", Agro.reserve(d, season, null, "", "2026-05-29", 45, null), 26);
		if (!Double.isNaN(Agro.reserve(d, null, null, "", "2027-01-01", 45, null))) bad++;
		System.out.println(bad == 0 ? "ALL OK" : bad + " WRONG");
		System.exit(bad == 0 ? 0 : 1);
	}
}
