package ro.meteoalarm.android;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The app's diary on the phone (Viorel 2026-11-02): everything it does, one file a day for 30 days
 * (files/log/2026-11-02.txt); each day the oldest goes, and its errors move to files/log/erori.txt,
 * kept 45 days. A line: "14:20:03.512 I DATE  forecast OK 41 KB" (I = information, W = warning, E = error).
 * Exported as one text file named after the phone, to read on the phone or share.
 */
final class Log {
	static final int DAYS = 30, ERROR_DAYS = 45;
	private static Context app;
	private static String today = "";
	private static final SimpleDateFormat DAY = new SimpleDateFormat("yyyy-MM-dd", Locale.US),
			TIME = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);

	static void init(Context ctx) {
		if (app == null && ctx != null) app = ctx.getApplicationContext();
	}

	/** v2.348: notes in the log that the screen turned; returns the new position (the caller keeps it). */
	static int turned(Context ctx, int was, int now, String where) {
		if (was != now) i(ctx, "ECRAN", "rotit în " + (now == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? "peisaj" : "portret") + " · " + where);
		return now;
	}

	static void i(Context ctx, String cat, String msg) {
		write(ctx, 'I', cat, msg);
	}

	/** A warning: something went wrong but the app got around it (W). */
	static void w(Context ctx, String cat, String msg) {
		write(ctx, 'W', cat, msg);
	}

	static void e(Context ctx, String cat, String msg) {
		write(ctx, 'E', cat, msg);
	}

	static void e(Context ctx, String cat, String msg, Throwable t) {
		write(ctx, 'E', cat, msg + (t == null ? "" : ": " + t.getClass().getSimpleName() + (t.getMessage() != null ? " " + t.getMessage() : "")));
	}

	/** v2.342: what the open screen is (set by a window while it is open), written with an unexpected stop. */
	interface Screen {
		String now();
	}

	static volatile Screen screen;

	/**
	 * v2.342 (Viorel 25.12: the app stopped on the NAVIGARE button and the log said nothing): an exception nobody caught is written
	 * at once, with the thread, the place in the code and the open screen; then the system stops the app as usual.
	 */
	static void crash(Context ctx, Thread th, Throwable t) {
		try {
			StringBuilder b = new StringBuilder("oprire neașteptată în firul " + (th == null ? "?" : th.getName()) + ": " + t.getClass().getName() + (t.getMessage() != null ? " " + t.getMessage() : ""));
			Screen sc = screen;
			if (sc != null) {
				try {
					b.append(" · ecran: ").append(sc.now());
				} catch (Throwable x) {
					b.append(" · ecran necitit");
				}
			}
			b.append(" · memorie liberă ").append(Runtime.getRuntime().freeMemory() / 1048576).append(" MB din ").append(Runtime.getRuntime().maxMemory() / 1048576);
			write(ctx, 'E', "OPRIRE", b.toString());
			int n = 0;
			for (Throwable c = t; c != null && n < 14; c = c.getCause() == c ? null : c.getCause()) {
				if (c != t) write(ctx, 'E', "OPRIRE", "cauza: " + c.getClass().getName() + (c.getMessage() != null ? " " + c.getMessage() : ""));
				int k = 0;
				for (StackTraceElement f : c.getStackTrace()) {
					if (k++ >= 8) break;
					write(ctx, 'E', "OPRIRE", "  la " + f.getClassName().replace("ro.meteoalarm.android.", "") + "." + f.getMethodName() + ":" + f.getLineNumber());
					n++;
				}
			}
		} catch (Throwable x) {
			// the log must never make the stop worse
		}
	}

	/** v2.342: at the start, why Android ended the last runs of the app (a crash, a native crash, no memory, a hang): once each. */
	static void exits(Context ctx) {
		if (android.os.Build.VERSION.SDK_INT < 30) return;
		try {
			android.app.ActivityManager am = (android.app.ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
			android.content.SharedPreferences pf = ctx.getSharedPreferences("exits", Context.MODE_PRIVATE);
			long seen = pf.getLong("seen", 0), top = seen;
			java.util.List<android.app.ApplicationExitInfo> l = am.getHistoricalProcessExitReasons(null, 0, 6);
			for (int k = l.size() - 1; k >= 0; k--) {
				android.app.ApplicationExitInfo e = l.get(k);
				if (e.getTimestamp() <= seen) continue;
				top = Math.max(top, e.getTimestamp());
				int r = e.getReason();
				if (r == android.app.ApplicationExitInfo.REASON_USER_REQUESTED || r == android.app.ApplicationExitInfo.REASON_USER_STOPPED || r == android.app.ApplicationExitInfo.REASON_PERMISSION_CHANGE) continue;
				String why = r == android.app.ApplicationExitInfo.REASON_CRASH ? "eroare în aplicație" : r == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE ? "eroare nativă (cod de sistem)"
						: r == android.app.ApplicationExitInfo.REASON_ANR ? "aplicația nu a răspuns" : r == android.app.ApplicationExitInfo.REASON_LOW_MEMORY ? "lipsă de memorie"
						: r == android.app.ApplicationExitInfo.REASON_SIGNALED ? "oprită de semnal " + e.getStatus() : r == android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE ? "consum prea mare"
						: r == android.app.ApplicationExitInfo.REASON_DEPENDENCY_DIED ? "a căzut o dependență" : r == android.app.ApplicationExitInfo.REASON_INITIALIZATION_FAILURE ? "pornire eșuată"
						: r == android.app.ApplicationExitInfo.REASON_OTHER ? "alt motiv" : "motiv " + r;
				write(ctx, r == android.app.ApplicationExitInfo.REASON_CRASH || r == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE || r == android.app.ApplicationExitInfo.REASON_ANR ? 'E' : 'W', "OPRIRE",
						"Android: ultima rulare s-a terminat la " + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(e.getTimestamp())) + ": " + why + (e.getDescription() != null ? " (" + e.getDescription() + ")" : "")
								+ " · importanță " + e.getImportance() + " · memorie " + e.getRss() / 1024 + " MB");
			}
			if (top > seen) pf.edit().putLong("seen", top).apply();
		} catch (Throwable x) {
			write(ctx, 'W', "OPRIRE", "motivele opririlor nu s-au putut citi: " + x);
		}
	}

	private static File dir(Context c) {
		File d = new File(c.getFilesDir(), "log");
		d.mkdirs();
		return d;
	}

	/** v2.286: the network warnings seen lately: text -> {when written, how many left out since}. */
	private static final java.util.HashMap<String, long[]> netSeen = new java.util.HashMap<String, long[]>();

	private static synchronized void write(Context ctx, char lvl, String cat, String msg) {
		// v2.151 (Viorel): a failure of the network is written as a warning, never as an error of the app.
		if (lvl == 'E' && msg != null && network(msg)) lvl = 'W';
		init(ctx);
		if (app == null) return;
		newVersion(app);
		if (lvl == 'W' && msg != null && network(msg)) {
			// v2.286 (Viorel, Xiaomi log 02.12: 301 warnings): the same network warning is written once
			// in 30 minutes; the next one says how many like it were left out.
			String key = cat + msg.replaceAll("[0-9]+", "#");
			long t0 = System.currentTimeMillis();
			long[] st = netSeen.get(key);
			if (st != null && t0 - st[0] < 30 * 60000L) {
				st[1]++;
				return;
			}
			if (st != null && st[1] > 0) msg = msg + " (încă " + st[1] + " la fel în ultimele 30 min)";
			netSeen.put(key, new long[] { t0, 0 });
		}
		try {
			Date now = new Date();
			String day = DAY.format(now);
			if (!day.equals(today)) {
				today = day;
				rotate(app, day);
			}
			StringBuilder b = new StringBuilder(64 + msg.length());
			b.append(TIME.format(now)).append(' ').append(lvl).append(' ');
			b.append(cat);
			for (int k = cat.length(); k < 7; k++) b.append(' ');
			b.append(' ');
			b.append(msg.replace('\n', ' ')).append('\n');
			append(new File(dir(app), day + ".txt"), b.toString());
			if (tripLine(lvl, cat, msg)) trip(app, now, lvl, cat, msg);
		} catch (Throwable t) {
			// the diary must never stop the app
		}
	}

	// --- v2.326 (Viorel 24.12): the trip diary -------------------------------------------------------
	/** Short lines, only on change, kept TRIP_DAYS days apart from the 30-day diary: where the phone was, the internet, the map downloads, the widget town, the warnings, NAVIGARE, the errors. */
	static final int TRIP_DAYS = 60;
	private static final int TRIP_MAX = 300 * 1024;
	private static String tripLast = "", tripDay = "";
	private static final java.util.HashSet<String> tripOnce = new java.util.HashSet<String>();

	private static boolean tripLine(char lvl, String cat, String msg) {
		if (msg == null) return false;
		if (lvl == 'E') return true;
		if (cat.equals("HĂRȚI") || cat.equals("NAVIGARE") || cat.equals("RETEA") || cat.equals("US")) return true;
		if (cat.equals("LOC")) return msg.contains("LOCALITATE SCHIMBATĂ") || msg.startsWith("prima localitate") || msg.contains("adăugată în lista");
		if (cat.equals("WIDGET")) return msg.contains(" -> ");
		if (cat.equals("DATE") || cat.equals("FUNDAL")) return msg.contains("avertizări MeteoAlarm OK") || msg.contains("Android a oprit");
		return false;
	}

	private static File tripFile(Context c) {
		return new File(dir(c), "calatorie.txt");
	}

	private static void trip(Context c, Date now, char lvl, String cat, String msg) throws Exception {
		String day = DAY.format(now);
		String norm = cat + msg.replaceAll("[0-9]+", "#");
		if (norm.equals(tripLast)) return;
		// the warnings of a country are written once a day (they come every 15 minutes)
		if (msg.contains("avertizări") && msg.contains("OK")) {
			String where = Fetcher.prefs(c).getString("locCountry", "?");
			if (!tripOnce.add(day + where)) return;
			msg = "avertizări primite în " + where.toUpperCase();
		}
		tripLast = norm;
		File f = tripFile(c);
		if (!day.equals(tripDay)) {
			tripDay = day;
			tripOnce.clear();
			String first = dayBefore(day, TRIP_DAYS - 1);
			StringBuilder keep = new StringBuilder();
			for (String l : read(f).split("\n")) if (l.length() >= 10 && l.substring(0, 10).compareTo(first) >= 0) keep.append(l).append('\n');
			FileOutputStream o = new FileOutputStream(f);
			o.write(keep.toString().getBytes("UTF-8"));
			o.close();
		}
		if (f.length() > TRIP_MAX) {
			String all = read(f);
			FileOutputStream o = new FileOutputStream(f);
			o.write(all.substring(all.length() / 2).getBytes("UTF-8"));
			o.close();
		}
		String loc = Fetcher.prefs(c).getString("locCountry", "");
		String m = msg.replace('\n', ' ');
		if (m.length() > 200) m = m.substring(0, 200);
		append(f, new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(now) + " [" + (loc.length() == 0 ? "--" : loc.toUpperCase()) + "] " + (lvl == 'I' ? "" : lvl + " ") + m + "\n");
	}

	private static void append(File f, String s) throws Exception {
		Writer w = new OutputStreamWriter(new FileOutputStream(f, true), "UTF-8");
		w.write(s);
		w.close();
	}

	private static String read(File f) {
		try {
			return Fetcher.readAll(new FileInputStream(f));
		} catch (Exception e) {
			return "";
		}
	}

	private static String dayBefore(String day, int n) {
		try {
			Calendar c = Calendar.getInstance();
			c.setTime(DAY.parse(day));
			c.add(Calendar.DAY_OF_MONTH, -n);
			return DAY.format(c.getTime());
		} catch (Exception e) {
			return "";
		}
	}

	/** v2.290 (Viorel 12.12): keeps the last 30 days (about 2 MB); the errors of an older day go to erori.txt, which keeps 45 days. (30 / 45 since v2.363; 14 / 21 before.) */
	private static void rotate(Context c, String day) {
		File d = dir(c);
		String first = dayBefore(day, DAYS - 1), firstErr = dayBefore(day, ERROR_DAYS - 1);
		String[] names = d.list();
		if (names == null) return;
		Arrays.sort(names);
		StringBuilder moved = new StringBuilder();
		for (String n : names) {
			if (!n.matches("\\d{4}-\\d{2}-\\d{2}\\.txt")) continue;
			String nd = n.substring(0, 10);
			if (nd.compareTo(first) >= 0) continue;
			File f = new File(d, n);
			for (String line : read(f).split("\n"))
				if (line.length() > 13 && line.charAt(13) == 'E') moved.append(nd).append(' ').append(line).append('\n');
			f.delete();
		}
		File err = new File(d, "erori.txt");
		StringBuilder keep = new StringBuilder();
		for (String line : read(err).split("\n"))
			if (line.length() >= 10 && line.substring(0, 10).compareTo(firstErr) >= 0) keep.append(line).append('\n');
		keep.append(moved);
		try {
			FileOutputStream out = new FileOutputStream(err);
			out.write(keep.toString().getBytes("UTF-8"));
			out.close();
		} catch (Exception e) {
			// keep going
		}
	}

	/** "Samsung SM-A546B (Galaxy A54 …)": the phone, for the file's name and its header. */
	static String device() {
		return (Build.MANUFACTURER + " " + Build.MODEL).trim();
	}

	/** One UI version from Samsung's build property (e.g. 90000 = 9.0), empty elsewhere. */
	private static String oneUi() {
		try {
			java.lang.reflect.Field f = Build.VERSION.class.getDeclaredField("SEM_PLATFORM_INT");
			int v = f.getInt(null) - 90000;
			if (v > 0) return " · One UI " + (v / 10000) + "." + (v % 10000) / 100;
		} catch (Throwable t) {
			// not a Samsung phone
		}
		return "";
	}

	static String header(Context c) {
		String ver = MainActivity.VERSION;
		return "Meteo Alarm — jurnal / log\n"
				+ "Dispozitiv: " + device() + " (" + Build.DEVICE + ", " + Build.PRODUCT + ")\n"
				+ "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")" + oneUi() + " · build " + Build.DISPLAY + "\n"
				+ "Aplicația: " + ver + "\n"
				+ "Ecran: " + c.getResources().getDisplayMetrics().widthPixels + "x" + c.getResources().getDisplayMetrics().heightPixels
				+ " px, densitate " + c.getResources().getDisplayMetrics().density + "\n"
				+ "Exportat: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()) + "\n";
	}

	/**
	 * v2.141 (Viorel): errors fixed in a version: a piece of the line and that version. Such an
	 * error, written by an older version, goes to the section ERORI REZOLVATE and is not counted.
	 */
	private static final String[][] FIXED = { { "lista NOA a eșuat: eroare server HTTP 400", "2.112" }, { "cutremure NOA a eșuat: eroare server HTTP 400", "2.112" } };
	static final String RESOLVED = "===== ERORI REZOLVATE (nu sunt numărate) =====";

	/** A version as a number: 2.112 -> 2112; the old numbering (v5.31, 2 decimals) comes before 2.000. */
	private static int verKey(String v) {
		try {
			int d = v.indexOf('.');
			int major = Integer.parseInt(v.substring(0, d));
			String f = v.substring(d + 1);
			return f.length() >= 3 ? major * 1000 + Integer.parseInt(f.substring(0, 3)) : 1000 + major * 100 + Integer.parseInt(f);
		} catch (Exception e) {
			return 0;
		}
	}

	/** The version that fixed this error line, or null; VER: the app's version when it was written (null: not known, older). */
	private static String fixedIn(String line, String ver) {
		for (String[] f : FIXED)
			if (line.contains(f[0]) && (ver == null || verKey(ver) < verKey(f[1]))) return f[1];
		return null;
	}

	/** The level of a line (I, W, E) or a space: "HH:mm:ss.SSS L" or "yyyy-MM-dd HH:mm:ss.SSS L". */
	static char level(String l) {
		if (l.length() > 14 && l.charAt(2) == ':' && l.charAt(12) == ' ' && l.charAt(14) == ' ') return l.charAt(13);
		if (l.length() > 25 && l.charAt(4) == '-' && l.charAt(23) == ' ' && l.charAt(25) == ' ') return l.charAt(24);
		return ' ';
	}

	/** v2.141 (Viorel): an error of the network (no answer in time, no internet): a warning, not an error of the app. */
	static boolean network(String l) {
		return l.contains("nu a răspuns la timp") || l.contains("fără internet") || l.contains("fără conexiune") || l.contains("eroare rețea:")
				|| l.contains("Unable to resolve host") || l.contains("nu au venit");
	}

	/**
	 * v2.289 (Viorel 12.12): after an update the errors and warnings already looked into do not count any
	 * more. At the first start of a new version the line is drawn at the last time the diary was shared
	 * or saved (LOG_SEEN; never: now). What is older goes to ANALIZATE and is not counted; what the
	 * new version wrote, and what was written after the last share, stays and counts.
	 */
	static final String ANALYZED = "===== ANALIZATE (înainte de actualizare, nenumărate) =====";
	private static boolean versionChecked;

	private static void newVersion(Context c) {
		if (versionChecked) return;
		versionChecked = true;
		try {
			android.content.SharedPreferences p = Fetcher.prefs(c);
			String ver = MainActivity.VERSION;
			if (ver.equals(p.getString("logVer", ""))) return;
			long seen = p.getLong("logSeen", 0), t = seen > 0 ? seen : System.currentTimeMillis();
			p.edit().putString("logVer", ver).putLong("logBase", t).apply();
		} catch (Throwable e) {
			// the diary must never stop the app
		}
	}

	/** The diary was shared or saved: what is in it now has been looked into. */
	static void markSeen(Context c) {
		try {
			Fetcher.prefs(c).edit().putLong("logSeen", System.currentTimeMillis()).apply();
		} catch (Throwable e) {
			// nothing
		}
	}

	/** The moment of the last update's line, as "yyyy-MM-dd HH:mm:ss.SSS" (empty: none). */
	private static String base(Context c) {
		long t = Fetcher.prefs(c).getLong("logBase", 0);
		return t > 0 ? new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date(t)) : "";
	}

	/** An error or a warning written before BASE (the day, "yyyy-MM-dd", and the line's "HH:mm:ss.SSS L ..." or a full stamp). */
	private static boolean before(String base, String day, String l) {
		if (base.length() == 0) return false;
		char v = level(l);
		if (v != 'E' && v != 'W') return false;
		String stamp = l.length() > 25 && l.charAt(4) == '-' ? l.substring(0, 23) : day + " " + l.substring(0, 12);
		return stamp.compareTo(base) < 0;
	}

	/** v2.291 (Viorel 12.12): deletes for good the errors and warnings already looked into (the ANALIZATE part); the rest stays. Returns how many lines went. */
	static synchronized int clearAnalyzed(Context c) {
		int gone = 0;
		try {
			init(c);
			String base = base(c);
			if (base.length() == 0) return 0;
			File d = dir(c);
			String[] names = d.list();
			List<File> files = new ArrayList<File>();
			files.add(new File(d, "erori.txt"));
			if (names != null) for (String n : names) if (n.matches("\\d{4}-\\d{2}-\\d{2}\\.txt")) files.add(new File(d, n));
			for (File f : files) {
				if (!f.exists()) continue;
				String day = f.getName().matches("\\d{4}-.*") ? f.getName().substring(0, 10) : "";
				StringBuilder keep = new StringBuilder();
				int n = 0;
				for (String l : read(f).split("\n")) {
					if (l.length() == 0) continue;
					if (before(base, day, l)) n++;
					else keep.append(l).append('\n');
				}
				if (n == 0) continue;
				gone += n;
				Writer w = new OutputStreamWriter(new FileOutputStream(f, false), "UTF-8");
				w.write(keep.toString());
				w.close();
			}
		} catch (Throwable e) {
			// the diary must never stop the app
		}
		return gone;
	}

	/** {lines, errors, warnings} of an export: errors = the real ones not yet fixed; the fixed ones are not counted. */
	static int[] tally(String text) {
		int[] n = new int[3];
		boolean fixed = false;
		for (String l : text.split("\n")) {
			if (l.startsWith("=====")) {
				fixed = l.equals(RESOLVED) || l.equals(ANALYZED);
				continue;
			}
			char v = level(l);
			if (v == ' ') continue;
			n[0]++;
			if (fixed) continue;
			if (v == 'W' || v == 'E' && network(l)) n[2]++;
			else if (v == 'E') n[1]++;
		}
		return n;
	}

	/** The whole diary in one text: the header, the errors section (45 days), the 30 days, then the fixed errors. */
	static synchronized String export(Context c) {
		init(c);
		StringBuilder b = new StringBuilder(header(c)), fixed = new StringBuilder(), done = new StringBuilder();
		String base = base(c);
		File d = dir(c);
		StringBuilder old = new StringBuilder();
		for (String l : read(new File(d, "erori.txt")).split("\n")) {
			if (l.length() == 0) continue;
			String f = fixedIn(l, null);
			if (f != null) fixed.append(l).append("  → rezolvată în v").append(f).append('\n');
			else if (before(base, "", l)) done.append(l).append('\n');
			else old.append(l).append('\n');
		}
		String tr = read(tripFile(c)).trim();
		b.append("\n===== CĂLĂTORIE (țara, internetul, hărțile, widgetul, avertizările, NAVIGARE; ").append(TRIP_DAYS).append(" de zile) =====\n").append(tr.length() > 0 ? tr + "\n" : "(nimic)\n");
		b.append("\n===== ERORI (zilele mai vechi, păstrate 45 de zile) =====\n").append(old.length() > 0 ? old : "(niciuna)\n");
		String[] names = d.list();
		List<String> days = new ArrayList<String>();
		if (names != null) for (String n : names) if (n.matches("\\d{4}-\\d{2}-\\d{2}\\.txt")) days.add(n);
		java.util.Collections.sort(days);
		java.util.regex.Pattern vp = java.util.regex.Pattern.compile("pornită Meteo Alarm Android v(\\d+\\.\\d+)");
		String ver = null;
		for (String n : days) {
			String day = n.substring(0, 10);
			b.append("\n===== ").append(day).append(" =====\n");
			for (String l : read(new File(d, n)).split("\n")) {
				if (l.length() == 0) continue;
				java.util.regex.Matcher m = vp.matcher(l);
				if (m.find()) ver = m.group(1);
				String f = level(l) == 'E' ? fixedIn(l, ver) : null;
				if (f != null) fixed.append(day).append(' ').append(l).append("  → rezolvată în v").append(f).append('\n');
				else if (before(base, day, l)) done.append(day).append(' ').append(l).append('\n');
				else b.append(l).append('\n');
			}
		}
		if (done.length() > 0) b.append('\n').append(ANALYZED).append('\n').append(done);
		if (fixed.length() > 0) b.append('\n').append(RESOLVED).append('\n').append(fixed);
		return b.toString();
	}

	/** The export written to the cache for sharing: its file. */
	static File exportFile(Context c) {
		File dir = new File(c.getCacheDir(), "log");
		dir.mkdirs();
		for (File o : dir.listFiles()) o.delete();
		File f = new File(dir, exportName());
		markSeen(c);
		try {
			FileOutputStream out = new FileOutputStream(f);
			out.write(export(c).getBytes("UTF-8"));
			out.close();
		} catch (Exception e) {
			// nothing to share
		}
		return f;
	}

	static String exportName() {
		return "MeteoAlarm-jurnal-" + device().replaceAll("[^A-Za-z0-9]+", "-") + "-" + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(new Date()) + ".txt";
	}
}
