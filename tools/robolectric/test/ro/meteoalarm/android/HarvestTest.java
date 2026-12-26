package ro.meteoalarm.android;

import org.junit.Test;

import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;

import static org.junit.Assert.*;

/** v2.359: the variety's maturity (phase 8a) and the harvest from the parcel's own days (8b). Plain Java. */
public class HarvestTest {
	private static final Agro.Crop WHEAT = Agro.crop("wheat"), MAIZE = Agro.crop("maize");

	private static Agro.Days days(String from, int n, double max, double min) {
		Agro.Days d = new Agro.Days();
		for (int k = 0; k < n; k++) d.put(Agro.plus(from, k), max, min, 0);
		return d;
	}

	private static String est(Agro.Crop c, String sow, String today, Agro.Days d, int mat) {
		String r = Crops.harvestEst(c, sow, today, d, 45, mat);
		System.out.println(c.key + " sown " + sow + " today " + today + " days " + (d == null ? 0 : d.date.size()) + " maturity " + mat + " -> " + r);
		return r;
	}

	@Test
	public void maturity() {
		String e = est(WHEAT, "2026-10-05", "2026-12-26", null, 0), m = est(WHEAT, "2026-10-05", "2026-12-26", null, 1),
				l = est(WHEAT, "2026-10-05", "2026-12-26", null, 2);
		assertEquals(Crops.harvestEst(WHEAT, "2026-10-05", "2026-12-26", null, 45), m);
		assertTrue(e.compareTo(m) < 0 && m.compareTo(l) < 0);
		assertEquals(Agro.stage(Agro.WINTER, 1050), Agro.stage(Agro.WINTER, 1050, 1));
		assertTrue(Agro.stage(Agro.WINTER, 1050, 0) > Agro.stage(Agro.WINTER, 1050, 2));
	}

	@Test
	public void ownMonths() {
		String today = "2026-07-25";
		String plain = est(MAIZE, "2026-04-20", today, days("2026-04-20", 97, 24, 12), 1);
		// the same known days, July warmer: the rest of July counts with the parcel's own means
		Agro.Days warm = days("2026-04-20", 72, 24, 12);
		for (int k = 72; k < 97; k++) warm.put(Agro.plus("2026-04-20", k), 36, 22, 0);
		Agro.Days hot = days("2026-04-20", 97, 36, 22);
		String a = est(MAIZE, "2026-04-20", today, warm, 1), b = est(MAIZE, "2026-04-20", today, hot, 1);
		assertTrue(a.compareTo(plain) < 0 && b.compareTo(a) <= 0);
		// 19 days of a month are not enough: the typical month, as without them
		Agro.Days few = days("2025-09-01", 19, 45, 30);
		assertEquals(est(MAIZE, "2026-09-01", "2026-09-01", null, 1), est(MAIZE, "2026-09-01", "2026-08-31", few, 1));
		// 20 days are
		Agro.Days enough = days("2025-09-01", 20, 45, 30);
		assertTrue(est(MAIZE, "2026-09-01", "2026-08-31", enough, 1).compareTo(est(MAIZE, "2026-09-01", "2026-08-31", few, 1)) < 0);
	}

	@Test
	public void state() {
		Crops.State st = new Crops.State();
		st.subs.get(0).crop = "maize";
		String old = st.text();
		assertEquals(1, Crops.State.of(old).subs.get(0).mat);
		st.subs.get(0).mat = 2;
		assertEquals(2, Crops.State.of(st.text()).subs.get(0).mat);
		assertEquals(2, st.copy().subs.get(0).mat);
		st.subs.get(0).mat = 1;
		assertEquals(old, st.text());
	}
}
