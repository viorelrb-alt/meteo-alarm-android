package ro.meteoalarm.android;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.InputStream;

import ro.meteoalarm.android.core.Tr;

/**
 * v2.365 (Fermier 3.0, faza 1; Viorel 26.12): the switch of Fermier 3.0 (off at the start) and the
 * 5 example parcels near Călărași (SIM 1-5, from assets/farm3/demo.json, made by tools/farm3/gen_demo.py).
 * While it is on, Parcels shows only the examples (their own keys "parcels3", "parcelOrder3", "parcelBin3"
 * and their own ids 880001-880005); the farmer's real parcels are not touched. The examples send no
 * notifications and are not in the backup or the export.
 */
final class Demo3 {
	private Demo3() {
	}

	static final long FIRST = 880001L, LAST = 880005L;

	static boolean isExample(long id) {
		return id >= FIRST && id <= LAST;
	}

	/** Fermier 3.0 is on (only in farmer mode). */
	static boolean on(Context ctx) {
		SharedPreferences p = Fetcher.prefs(ctx);
		return p.getBoolean("farmer", false) && p.getBoolean("f3", false);
	}

	/** Turns Fermier 3.0 on or off; the first time (and when the examples are gone) they are made. */
	static void set(Context ctx, boolean on) {
		SharedPreferences p = Fetcher.prefs(ctx);
		p.edit().putBoolean("f3", on).commit();
		if (on && p.getString("parcels3", "").trim().length() == 0 && !p.getBoolean("f3gone", false)) seed(ctx);
		Log3.i(ctx, "START", "Fermier 3.0 " + (on ? "pornit" : "oprit") + " · parcele reale: " + Parcels.real(ctx).size() + " (" + (on ? "ascunse, neatinse" : "înapoi la vedere") + ")");
		if (on) Log3.i(ctx, "EXEMPLE", Parcels.all(ctx).size() + " parcele de exemplu (SIM 1-5)");
	}

	/** "Reia exemplele": the 5 examples as at the start (their records, data and relief are made again). */
	static void reset(Context ctx) {
		SharedPreferences p = Fetcher.prefs(ctx);
		for (long id = FIRST; id <= LAST; id++) forget(ctx, id);
		p.edit().remove("parcels3").remove("parcelOrder3").remove("parcelBin3").remove("f3gone").commit();
		seed(ctx);
		Log3.i(ctx, "EXEMPLE", "exemplele reluate de la început (" + Parcels.all(ctx).size() + " parcele)");
	}

	/** Writes the examples' parcels and their histories from the asset. */
	static synchronized void seed(Context ctx) {
		try {
			InputStream in = ctx.getAssets().open("farm3/demo.json");
			JSONObject o = new JSONObject(Fetcher.readAll(in));
			in.close();
			Fetcher.prefs(ctx).edit().putString("parcels3", o.optString("parcels")).commit();
			JSONObject cf = o.optJSONObject("cropFiles");
			String[] keys = { "state", "log", "days", "bin" };
			for (long id = FIRST; id <= LAST; id++) {
				JSONObject one = cf == null ? null : cf.optJSONObject(String.valueOf(id));
				String[] fs = CropStore.files(id);
				for (int k = 0; k < fs.length; k++) {
					if (one != null && one.has(keys[k])) Fetcher.write(ctx, fs[k], one.optString(keys[k]));
					else ctx.deleteFile(fs[k]);
				}
			}
			Log3.i(ctx, "EXEMPLE", "5 parcele de exemplu scrise din fișierul aplicației");
		} catch (Exception e) {
			Log.e(ctx, "F3", "parcelele de exemplu", e);
			Log3.i(ctx, "EROARE", "parcelele de exemplu nu s-au putut scrie: " + e);
		}
	}

	private static void forget(Context ctx, long id) {
		for (String f : CropStore.files(id)) ctx.deleteFile(f);
		ctx.deleteFile(Parcels.dataFile(id));
		ctx.deleteFile(Parcels.statsFile(id));
		ctx.deleteFile(Parcels.seasonFile(id));
		for (String part : new String[] { "forecast.json", "uv.json", "air.json", "warn.xml" }) ctx.deleteFile(Fetcher.parcelFile(id, part));
		Fetcher.prefs(ctx).edit().remove("pd3_" + id).remove("pmf_" + id).remove("pms_" + id).remove("pf_" + id).apply();
		ParcelData3.forget(ctx, id);
	}

	/** The text of the card in Settings. */
	static String sub(boolean on) {
		return on ? Tr.t("Example parcels. Yours are safe and come back when you turn Fermier 3.0 off.", "Parcele de exemplu. Ale tale sunt în siguranță și revin când oprești Fermier 3.0.")
				: Tr.t("New functions are being built. Turn it on to try them.", "Se lucrează la funcții noi. Pornește-l ca să le încerci.");
	}
}
