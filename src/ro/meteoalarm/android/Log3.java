package ro.meteoalarm.android;

import android.content.Context;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * v3.010 (Fermier 3.0, faza 1; Viorel 26.12): the trial diary ("Jurnal de probă"): only what
 * Fermier 3.0 uses (the switch, the example parcels, the parcel's data, the soil and relief downloads),
 * in its own file, so it can be saved on the phone and read without the rest of the app's diary.
 * A line: "26.12 23:41:02 TEREN SIM 1: ..."; the last 30 days are kept (at most 3000 lines).
 */
final class Log3 {
	private Log3() {
	}

	static final String FILE = "f3-log.txt";
	private static final int MAX = 3000;
	private static final SimpleDateFormat STAMP = new SimpleDateFormat("dd.MM HH:mm:ss", Locale.US);

	static synchronized void i(Context ctx, String cat, String msg) {
		// v3.012: the Terrain layer is in Fermier 2.0 too; the trial log stays Fermier 3.0's.
		if (!Demo3.on(ctx) && (cat.equals("TEREN") || cat.equals("CONTUR") || cat.equals("ÎMPARTE"))) return;
		try {
			String old = Fetcher.read(ctx, FILE);
			StringBuilder b = new StringBuilder(old == null ? "" : old);
			b.append(STAMP.format(new Date())).append(' ').append(cat).append(' ').append(msg.replace('\n', ' ')).append('\n');
			String s = b.toString();
			int n = 0;
			for (int k = 0; k < s.length(); k++) if (s.charAt(k) == '\n') n++;
			if (n > MAX) {
				int cut = 0;
				for (int drop = n - MAX; drop > 0; drop--) cut = s.indexOf('\n', cut) + 1;
				s = s.substring(cut);
			}
			Fetcher.write(ctx, FILE, s);
		} catch (Exception e) {
			// a diary must never stop the app
		}
		Log.i(ctx, "F3", cat + " " + msg);
	}

	/** The diary's text, with a header (version, phone). */
	static String text(Context ctx) {
		String t = Fetcher.read(ctx, FILE);
		return "Jurnal de probă Fermier 3.0 · Meteo Alarm Android v" + BuildInfo.VER + " · " + Log.device() + "\n"
				+ "Parcele de exemplu: " + (Demo3.on(ctx) ? "pornit" : "oprit") + "\n\n" + (t == null || t.length() == 0 ? "(gol)\n" : t);
	}

	static void clear(Context ctx) {
		Fetcher.write(ctx, FILE, "");
	}

	static String name() {
		return "MeteoAlarm-jurnal-de-proba-" + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(new Date()) + ".txt";
	}
}
