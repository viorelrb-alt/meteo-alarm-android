import ro.meteoalarm.android.core.*;

/** v2.351: checks the disease rules per crop on made-up hours. Run: tools/check/run.sh (prints a table, exits 1 on a wrong value). */
public class DiseaseCheck {
	static int bad = 0;

	/** 96 hours from 2026-06-10; hours H0..H1 get humidity HUM, temperature T and RAIN mm each; the rest is dry and cool. */
	static Farm.Data data(int h0, int h1, double hum, double t, double rain, String month) {
		int n = 96;
		Farm.Data d = new Farm.Data();
		d.time = new String[n];
		d.temp = new double[n]; d.hum = new double[n]; d.precip = new double[n];
		for (int k = 0; k < n; k++) {
			d.time[k] = "2026-" + month + "-10T" + String.format("%02d", k % 24) + ":00";
			boolean on = k >= h0 && k < h1;
			d.temp[k] = on ? t : 20;
			d.hum[k] = on ? hum : 50;
			d.precip[k] = on ? rain : 0;
		}
		return d;
	}

	static int pct(String key, Farm.Data d) {
		int[] run = Agro.fungalRun(d, 0, 48);
		return Agro.diseasePct(Agro.crop(key), d, 0, 48, run);
	}

	static void expect(String what, int got, int want) {
		System.out.println((got == want ? "ok   " : "FAIL ") + what + ": " + got + " (expected " + want + ")");
		if (got != want) bad++;
	}

	public static void main(String[] a) {
		Farm.Data d12 = data(2, 14, 95, 15, 0, "06"), d3 = data(2, 5, 95, 15, 0, "06");
		expect("potato 12 h RH 95 %, 15 C", pct("potato", d12), 100);
		expect("potato 3 h", pct("potato", d3), 0);
		expect("potato 6 h", pct("potato", data(2, 8, 95, 15, 0, "06")), 55);
		expect("potato 12 h at 8 C", pct("potato", data(2, 14, 95, 8, 0, "06")), 0);
		expect("alfalfa = fungalPct (12 h)", pct("alfalfa", d12), Agro.fungalPct(Agro.fungalRun(d12, 0, 48)[0]));
		expect("orchard = fungalPct (12 h)", pct("orchard", d12), Agro.fungalPct(Agro.fungalRun(d12, 0, 48)[0]));
		expect("no crop = fungalPct", Agro.diseasePct(null, d12, 0, 48, Agro.fungalRun(d12, 0, 48)), 67);
		expect("wheat 12 h wet at 15 C", pct("wheat", d12), 100);
		expect("wheat 8 h wet at 15 C", pct("wheat", data(2, 10, 95, 15, 0, "06")), 67);
		expect("wheat 8 h wet at 15 C + 8 mm rain", pct("wheat", data(2, 10, 95, 15, 1, "06")), 77);
		expect("wheat 3 h", pct("wheat", d3), 0);
		expect("wheat 12 h at 25 C", pct("wheat", data(2, 14, 95, 25, 0, "06")), 0);
		expect("barley 12 h = wheat", pct("barley", d12), 100);
		expect("vine, wet June, 12 mm: keeps the generic 67", pct("vine", data(2, 14, 95, 15, 1, "06")), 67);
		expect("vine, 12 h wet, no rain: half of 67", pct("vine", d12), 34);
		expect("vine, wet but January: half of 67", pct("vine", data(2, 14, 95, 15, 1, "01")), 34);
		expect("vine, 3 h wet, 12 mm rain: floor 60", pct("vine", data(2, 5, 95, 15, 4, "06")), 60);
		// missing data: NaN hours never make a risk
		Farm.Data nan = data(2, 14, Double.NaN, 15, 0, "06");
		expect("potato with humidity missing", pct("potato", nan), 0);
		expect("wheat with temperature missing", pct("wheat", data(2, 14, 95, Double.NaN, 0, "06")), 0);
		System.out.println(bad == 0 ? "ALL OK" : bad + " WRONG");
		System.exit(bad == 0 ? 0 : 1);
	}
}
