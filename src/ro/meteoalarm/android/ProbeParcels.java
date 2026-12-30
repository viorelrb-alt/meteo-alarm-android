package ro.meteoalarm.android;

import android.content.Context;

import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;

/**
 * v3.030.04 (Viorel 30.12): three trial parcels for Fermier 2.0 with a history of several years (sowing, treatments, harvests,
 * the weather of each season), to try "Compare seasons", the Statistics and the export on data that look real. They are
 * ordinary parcels named PROBĂ; Settings adds and removes them, and only them.
 */
final class ProbeParcels {
	private ProbeParcels() {
	}

	static final long FIRST = 880201L, LAST = 880203L;

	static boolean is(long id) {
		return id >= FIRST && id <= LAST;
	}

	/** Some trial parcel is in the list. */
	static boolean has(Context ctx) {
		for (Parcels.Parcel p : Parcels.real(ctx)) if (is(p.id)) return true;
		return false;
	}

	/** { crop, name, sowing date of each closed season..., } — the first of each row is the crop, then the seasons as "sow|harvest|t/ha". */
	private static final String[][] PLAN = {
			{ "wheat", "PROBĂ 1 Grâu", "2023-10-12|2024-07-10|6.4", "2024-10-15|2025-07-08|5.1", "2025-10-14|2026-07-09|6.8", "OPEN:2026-10-14" },
			{ "maize", "PROBĂ 2 Porumb", "2024-04-20|2024-09-25|9.2", "2025-04-25|2025-09-30|8.1", "2026-04-22|2026-09-28|9.6" },
			{ "rapeseed", "PROBĂ 3 Rapiță", "2024-08-28|2025-07-02|3.4", "2025-08-30|2026-07-05|3.9" } };

	/** Adds the three parcels (the ones already there are not made again). */
	static synchronized void add(Context ctx) {
		if (Demo3.on(ctx)) return; // the examples of Fermier 3.0 keep their own list
		for (int i = 0; i < PLAN.length; i++) {
			long id = FIRST + i;
			boolean there = false;
			for (Parcels.Parcel q : Parcels.real(ctx)) if (q.id == id) there = true;
			if (there) continue;
			String[] row = PLAN[i];
			Parcels.Parcel p = new Parcels.Parcel();
			p.id = id;
			p.name = row[1];
			p.lat = 44.2 + 0.01 * i;
			p.lon = 27.3 + 0.012 * i;
			p.alerts = false;
			double a = p.lat - 0.0015, b = p.lat + 0.0015, c = p.lon - 0.002, d = p.lon + 0.002;
			p.corners = new double[] { a, c, a, d, b, d, b, c };
			String open = "";
			String first = "";
			for (int k = 2; k < row.length; k++) {
				if (row[k].startsWith("OPEN:")) open = row[k].substring(5);
				else if (first.length() == 0) first = row[k].split("\\|")[0];
			}
			p.crop = open.length() > 0 ? row[0] : "";
			p.ctype = open.length() > 0 ? Agro.crop(row[0]).type : -1;
			p.sow = open;
			p.seasonSow = first;
			for (String f : CropStore.files(id)) ctx.deleteFile(f);
			Parcels.put(ctx, p);
			Agro.Days days = new Agro.Days();
			for (int k = 2; k < row.length; k++) {
				if (row[k].startsWith("OPEN:")) continue;
				String[] s = row[k].split("\\|");
				season(ctx, id, row[0], s[0], s[1], Double.parseDouble(s[2]), i, days);
			}
			CropStore.keepDays(ctx, p, days);
			Log.i(ctx, "FERMIER", "parcelă de probă adăugată: " + p.name);
		}
	}

	/** One closed season: sowing, two sprayings (one a month before the harvest, with its pause), irrigation for the maize, the harvest. */
	private static void season(Context ctx, long id, String crop, String sow, String harvest, double tha, int n, Agro.Days days) {
		Crops.Ev e = CropStore.ev(Crops.SOW, "");
		e.date = sow;
		e.time = "09:00";
		e.put("crop", crop);
		CropStore.add(ctx, id, e);
		e = CropStore.ev(Crops.TREAT, "");
		e.date = Agro.plus(sow, 120);
		e.time = "07:30";
		e.put("product", "Fungicid de probă").put("type", "fungicide").put("dose", 0.8).put("unit", "l/ha").put("phi", "21");
		CropStore.add(ctx, id, e);
		e = CropStore.ev(Crops.TREAT, "");
		e.date = Agro.plus(harvest, -45);
		e.time = "06:45";
		e.put("product", "Insecticid de probă").put("type", "insecticide").put("dose", 0.3).put("unit", "l/ha").put("phi", "14");
		CropStore.add(ctx, id, e);
		if (crop.equals("maize")) {
			e = CropStore.ev(Crops.IRRIG, "");
			e.date = Agro.plus(harvest, -70);
			e.time = "20:00";
			e.put("mm", 30);
			CropStore.add(ctx, id, e);
		}
		e = CropStore.ev(Crops.HARVEST, "");
		e.date = harvest;
		e.time = "11:00";
		e.put("crop", crop).put("type", String.valueOf(Agro.crop(crop).type)).put("sow", sow).put("tha", tha);
		CropStore.add(ctx, id, e);
		// the weather of the season: warm in summer, cool in winter, some rain days (made up, the same every time)
		for (String d = sow; d.compareTo(harvest) <= 0; d = Agro.plus(d, 1)) {
			java.util.Calendar c = java.util.Calendar.getInstance();
			c.setTimeInMillis(Agro.millis(d));
			int doy = c.get(java.util.Calendar.DAY_OF_YEAR);
			double max = 13 + 13 * Math.sin((doy - 100) * 2 * Math.PI / 365) + (doy * 7 + n * 3) % 5;
			double rain = (doy * 5 + n * 2 + d.hashCode() % 3) % 9 == 0 ? 6 + (doy % 7) : 0;
			days.put(d, Math.round(max * 10) / 10.0, Math.round((max - 9) * 10) / 10.0, rain);
		}
	}

	/** Removes the trial parcels and what they hold (nothing else). */
	static synchronized void remove(Context ctx) {
		for (long id = FIRST; id <= LAST; id++) {
			boolean there = false;
			for (Parcels.Parcel q : Parcels.real(ctx)) if (q.id == id) there = true;
			if (!there) continue;
			Parcels.delete(ctx, id);
			for (String f : CropStore.files(id)) ctx.deleteFile(f);
			ctx.deleteFile(Parcels.dataFile(id));
			ctx.deleteFile(Parcels.statsFile(id));
			ctx.deleteFile(Parcels.seasonFile(id));
			Log.i(ctx, "FERMIER", "parcelă de probă ștearsă: " + id);
		}
	}
}
