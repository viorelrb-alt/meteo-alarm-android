package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import ro.meteoalarm.android.core.Tr;

/**
 * v2.360 (Viorel 26.12): backup copies of the parcels' data (the parcels, their crops and history, their notifications
 * and the bin), in the same file as Export. By hand (Save, Google Drive, Send) and by itself, as often as the farmer
 * chooses. v2.361 (Viorel 26.12): the automatic copies go into a folder the app makes itself, inside its own storage (the
 * farmer chooses no folder; the last 4 are kept; they go with the app when it is removed). A copy is made only when the
 * data changed since the last one, and never when there is no parcel.
 */
final class ParcelCopy {
	/** 0 off, 1 every 14 days (the default), 2 monthly, 3 every two months (Viorel 26.12). */
	static final String FREQ = "bkpFreq", LAST = "bkpLast", HASH = "bkpHash", ERR = "bkpErr";
	static final int KEEP = 4;
	static final String PREFIX = "MeteoAlarm-parcele-";
	private static final long DAY = 86400000L;

	private ParcelCopy() {
	}

	static Backup.Sel sel() {
		Backup.Sel s = new Backup.Sel();
		s.on[Backup.PARCELS] = s.on[Backup.CROPS] = s.on[Backup.BELLS] = s.on[Backup.BIN] = true;
		return s;
	}

	/** v3.030.02 (Viorel 30.12): the name of a file the farmer takes out: "Parcel data - <date of the export>". */
	static String exportName(long at) {
		// v3.030.03: a translation never adds a folder to the name
		return Tr.t("Parcel data", "Date parcele").replaceAll("[\\\\/:*?\"<>|]", "-") + " - " + new java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.US).format(new java.util.Date(at)) + EXT;
	}

	/**
	 * v3.031 (Viorel 30.12): the parcels' copies end in .mpj (Meteo Alarm parcels); the text inside is the same JSON as before. The older
	 * copies (.json) are still read, listed and cleaned. An extension the phone's "Save" does not know is kept as it is (with the
	 * "application/octet-stream" type it adds none); the picker of an import shows every file (the type is any).
	 */
	static final String EXT = ".mpj", OLD_EXT = ".json";

	/** The type the phone's Save and Send are given for a copy. */
	static final String MIME = "application/octet-stream";

	/** A copy of the parcels, by its name: .mpj, or .json from before. */
	static boolean isCopy(String name) {
		return name != null && (name.endsWith(EXT) || name.endsWith(OLD_EXT));
	}

	static String fileName(long at) {
		return PREFIX + new java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US).format(new java.util.Date(at)) + EXT;
	}

	static int freq(Context ctx) {
		return Fetcher.prefs(ctx).getInt(FREQ, 1);
	}

	/** The folder of the automatic copies (made by the app, not seen by the phone's file manager). */
	static java.io.File dir(Context ctx) {
		java.io.File d = new java.io.File(ctx.getFilesDir(), "copii");
		d.mkdirs();
		return d;
	}

	/** The automatic copies kept, newest first. */
	static List<java.io.File> copies(Context ctx) {
		java.io.File[] all = dir(ctx).listFiles();
		List<java.io.File> out = new ArrayList<java.io.File>();
		if (all != null) for (java.io.File f : all) if (f.getName().startsWith(PREFIX) && isCopy(f.getName())) out.add(f);
		Collections.sort(out, new java.util.Comparator<java.io.File>() {
			public int compare(java.io.File x, java.io.File y) {
				return y.getName().compareTo(x.getName());
			}
		});
		return out;
	}

	static long every(int freq) {
		return (freq == 1 ? 14 : freq == 2 ? 30 : 60) * DAY;
	}

	/** True when an automatic copy is due at NOW (an hour early counts: the background work comes when it comes). */
	static boolean due(int freq, long last, long now) {
		return freq > 0 && (last == 0 || now < last || now - last >= every(freq) - 3600000L);
	}

	/** The data's fingerprint: the file without its time, version and device. */
	static String hash(String text) {
		try {
			org.json.JSONObject o = new org.json.JSONObject(text);
			o.remove("time");
			o.remove("version");
			o.remove("device");
			byte[] d = java.security.MessageDigest.getInstance("MD5").digest(o.toString().getBytes("UTF-8"));
			return new java.math.BigInteger(1, d).toString(16);
		} catch (Exception e) {
			return "";
		}
	}

	/** The newest KEEP names stay; the others of this app's copies are returned, to be removed. */
	static List<String> old(List<String> names) {
		List<String> ours = new ArrayList<String>();
		for (String n : names) if (n != null && n.startsWith(PREFIX) && isCopy(n)) ours.add(n);
		Collections.sort(ours, Collections.reverseOrder());
		return ours.size() <= KEEP ? new ArrayList<String>() : new ArrayList<String>(ours.subList(KEEP, ours.size()));
	}

	// --- The reminder to export (Viorel 26.12: a notification and a box in the menu) ---------------

	/** The last export by hand (Save, Google Drive, Send) and what it held; the last notification. */
	static final String SENT = "bkpSent", SENT_HASH = "bkpSentHash", ASKED = "bkpAsked", SINCE = "bkpSince";
	static final int NOTICE = 0x300000;

	/** An export by hand was made: the reminder goes. An export of only some parcels does not count. */
	// --- v3.030.04 (Viorel 30.12): the copies the farmer saved, kept by address ------------------------------

	/** A copy saved by hand: its address, name, time and number of parcels. */
	static final class Mine {
		android.net.Uri uri;
		String name;
		long at;
		int parcels;
	}

	private static final String MINE = "copiiSalvate";

	static void remember(Context ctx, android.net.Uri uri, String name, int parcels) {
		try {
			org.json.JSONArray all = new org.json.JSONArray();
			org.json.JSONObject o = new org.json.JSONObject();
			o.put("u", uri.toString()).put("n", name).put("t", System.currentTimeMillis()).put("p", parcels);
			all.put(o);
			org.json.JSONArray old = new org.json.JSONArray(Fetcher.prefs(ctx).getString(MINE, "[]"));
			for (int i = 0; i < old.length() && all.length() < 12; i++) if (!old.getJSONObject(i).getString("u").equals(uri.toString())) all.put(old.getJSONObject(i));
			Fetcher.prefs(ctx).edit().putString(MINE, all.toString()).apply();
		} catch (Exception e) {
			Log.e(ctx, "EXPORT", "adresa copiei salvate", e);
		}
	}

	/** The saved copies still there (the newest first); one that was deleted or moved is forgotten. */
	static List<Mine> mine(Context ctx) {
		List<Mine> r = new ArrayList<Mine>();
		try {
			org.json.JSONArray all = new org.json.JSONArray(Fetcher.prefs(ctx).getString(MINE, "[]"));
			org.json.JSONArray keep = new org.json.JSONArray();
			for (int i = 0; i < all.length(); i++) {
				org.json.JSONObject o = all.getJSONObject(i);
				Mine m = new Mine();
				m.uri = android.net.Uri.parse(o.getString("u"));
				m.name = o.optString("n", "");
				m.at = o.optLong("t");
				m.parcels = o.optInt("p");
				if (!readable(ctx, m.uri)) continue;
				r.add(m);
				keep.put(o);
			}
			if (keep.length() != all.length()) Fetcher.prefs(ctx).edit().putString(MINE, keep.toString()).apply();
		} catch (Exception e) {
			Log.e(ctx, "EXPORT", "copiile salvate", e);
		}
		return r;
	}

	private static boolean readable(Context ctx, android.net.Uri u) {
		try {
			if ("file".equals(u.getScheme())) return new java.io.File(u.getPath()).exists();
			android.database.Cursor c = ctx.getContentResolver().query(u, new String[] { android.provider.OpenableColumns.SIZE }, null, null, null);
			if (c == null) return false;
			try {
				return c.moveToFirst();
			} finally {
				c.close();
			}
		} catch (Exception e) {
			return false;
		}
	}

	/** Where the last copy was saved (the picker of "Choose a file" opens there), null when none is kept. */
	static android.net.Uri lastSaved(Context ctx) {
		List<Mine> m = mine(ctx);
		return m.isEmpty() ? null : m.get(0).uri;
	}

	// --- v3.030.05 (Viorel 30.12): the folder of the copies: once allowed, all of them are listed at Import ----------

	private static final String TREE = "copyTree";

	/** The folder of the copies the farmer allowed (null: none yet). */
	static android.net.Uri tree(Context ctx) {
		String t = Fetcher.prefs(ctx).getString(TREE, "");
		return t.length() == 0 ? null : android.net.Uri.parse(t);
	}

	/** True when the folder is allowed and the phone still keeps the permission. */
	static boolean treeKept(Context ctx) {
		android.net.Uri t = tree(ctx);
		if (t == null || android.os.Build.VERSION.SDK_INT < 21) return false;
		try {
			for (android.content.UriPermission up : ctx.getContentResolver().getPersistedUriPermissions())
				if (up.getUri().equals(t) && up.isReadPermission()) return true;
		} catch (Exception e) {
			Log.e(ctx, "EXPORT", "permisiunile păstrate", e);
		}
		return false;
	}

	/** The folder is kept: the phone keeps the permission, the app the address. */
	static void keepTree(Context ctx, android.net.Uri tree) {
		try {
			ctx.getContentResolver().takePersistableUriPermission(tree, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
			android.net.Uri old = tree(ctx);
			if (old != null && !old.equals(tree)) {
				try {
					ctx.getContentResolver().releasePersistableUriPermission(old, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
				} catch (Exception none) {
					// the old one was already gone
				}
			}
			Fetcher.prefs(ctx).edit().putString(TREE, tree.toString()).apply();
			Log.i(ctx, "EXPORT", "folderul copiilor: " + tree);
		} catch (Exception e) {
			Log.e(ctx, "EXPORT", "folderul copiilor nu poate fi păstrat", e);
		}
	}

	/** Where the window of the folder opens: the folder of the last saved copy (the phone's own storage and the card; null elsewhere). */
	static android.net.Uri treeHint(Context ctx) {
		android.net.Uri f = lastSaved(ctx);
		if (f == null || android.os.Build.VERSION.SDK_INT < 21) return null;
		try {
			String id = android.provider.DocumentsContract.getDocumentId(f);
			int slash = id.lastIndexOf('/');
			if (slash < 0 || !"com.android.externalstorage.documents".equals(f.getAuthority())) return null;
			return android.provider.DocumentsContract.buildTreeDocumentUri(f.getAuthority(), id.substring(0, slash));
		} catch (Exception e) {
			return null;
		}
	}

	/** A copy found in the folder. */
	static final class Found {
		android.net.Uri uri;
		String id, name;
		long at;
		int parcels;
	}

	/** What reading the folder gave: the copies, or that the folder cannot be reached any more (LOST), or that none was allowed. */
	static final class Scan {
		final List<Found> list = new ArrayList<Found>();
		boolean lost, none;
	}

	private static final long BIGGEST = 30L * 1024 * 1024;

	/** The copies of this app in the allowed folder, the newest first; off the main thread. A file that is not an export of this app is left out. */
	static Scan scan(Context ctx) {
		Scan r = new Scan();
		android.net.Uri tree = tree(ctx);
		if (tree == null) {
			r.none = true;
			return r;
		}
		if (!treeKept(ctx)) {
			r.lost = true;
			return r;
		}
		List<Found> cand = new ArrayList<Found>();
		android.database.Cursor c = null;
		try {
			android.net.Uri kids = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, android.provider.DocumentsContract.getTreeDocumentId(tree));
			c = ctx.getContentResolver().query(kids, new String[] { android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID, android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
					android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED, android.provider.DocumentsContract.Document.COLUMN_SIZE, android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE }, null, null, null);
			if (c == null) {
				r.lost = true;
				return r;
			}
			while (c.moveToNext()) {
				String name = c.getString(1);
				if (name == null || !name.toLowerCase(java.util.Locale.ROOT).endsWith(".json") || android.provider.DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(4))) continue;
				if (c.getLong(3) > BIGGEST) continue;
				Found f = new Found();
				f.id = c.getString(0);
				f.name = name;
				f.at = c.getLong(2);
				f.uri = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, f.id);
				cand.add(f);
			}
		} catch (Exception e) {
			Log.e(ctx, "EXPORT", "folderul copiilor nu se poate citi", e);
			r.lost = true;
			return r;
		} finally {
			if (c != null) c.close();
		}
		Collections.sort(cand, new java.util.Comparator<Found>() {
			public int compare(Found x, Found y) {
				return x.at == y.at ? 0 : x.at < y.at ? 1 : -1;
			}
		});
		for (int i = 0; i < cand.size() && i < 60 && r.list.size() < 40; i++) {
			Found f = cand.get(i);
			try {
				java.io.InputStream in = ctx.getContentResolver().openInputStream(f.uri);
				if (in == null) continue;
				java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
				byte[] b = new byte[16384];
				for (int n; (n = in.read(b)) > 0;) out.write(b, 0, n);
				in.close();
				org.json.JSONObject o = Backup.read(out.toString("UTF-8"));
				if (o == null) continue;
				f.parcels = Backup.fileParcels(o).size();
				r.list.add(f);
			} catch (Exception e) {
				Log.i(ctx, "EXPORT", "fișier sărit: " + f.name + " " + e);
			}
		}
		Log.i(ctx, "EXPORT", "copii în folder: " + r.list.size() + " din " + cand.size() + " fișiere .json");
		return r;
	}

	/** A line of a copy for its button: the name without ".json", then the time and the parcels. */
	static String copyText(String name, long at, int parcels) {
		String n = name.toLowerCase(java.util.Locale.ROOT).endsWith(".json") ? name.substring(0, name.length() - 5) : name;
		return n + "\n" + new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.US).format(new java.util.Date(at))
				+ (parcels > 0 ? " · " + parcels + " " + Tr.t("parcels", "parcele") : "");
	}

	static void sent(Context ctx, Backup.Sel used) {
		if (!used.on[Backup.PARCELS] || !used.on[Backup.CROPS] || !used.offParcels.isEmpty()) return;
		try {
			Fetcher.prefs(ctx).edit().putLong(SENT, System.currentTimeMillis()).putString(SENT_HASH, hash(Backup.export(ctx, autoSel()))).remove(SINCE).apply();
		} catch (Exception e) {
			Log.e(ctx, "EXPORT", "amintirea copiei de rezervă", e);
			return;
		}
		android.app.NotificationManager nm = (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
		if (nm != null) nm.cancel(NOTICE);
	}

	/** True when the farmer should be reminded: the data changed since the last export, and it is time (by the chosen frequency). */
	static boolean remind(Context ctx, long now) {
		SharedPreferences p = Fetcher.prefs(ctx);
		if (!p.getBoolean("farmer", false) || !ownParcels(ctx) || !due(freq(ctx), p.getLong(SENT, 0), now)) return false;
		try {
			if (hash(Backup.export(ctx, autoSel())).equals(p.getString(SENT_HASH, ""))) return false;
			if (p.getLong(SINCE, 0) == 0) p.edit().putLong(SINCE, now).apply();
			return true;
		} catch (Exception e) {
			Log.e(ctx, "EXPORT", "amintirea copiei de rezervă", e);
			return false;
		}
	}

	/** True when the reminder has waited a whole period more: its box turns red. */
	static boolean late(Context ctx, long now) {
		long since = Fetcher.prefs(ctx).getLong(SINCE, 0);
		return since > 0 && freq(ctx) > 0 && now - since >= every(freq(ctx));
	}

	/** The notification, once per period, by day only (off the main thread). */
	static synchronized void ask(Context ctx, java.util.Calendar at) {
		SharedPreferences p = Fetcher.prefs(ctx);
		long now = at.getTimeInMillis();
		int h = at.get(java.util.Calendar.HOUR_OF_DAY);
		if (h < FarmAlerts.FROM_HOUR || h >= FarmAlerts.TO_HOUR || !Notifier.on(ctx) || !due(freq(ctx), p.getLong(ASKED, 0), now) || !remind(ctx, now)) return;
		p.edit().putLong(ASKED, now).apply();
		String title = Tr.t("Backup copy of the parcels", "Copie de rezervă a parcelelor");
		String body = Tr.t("Your parcels changed. Tap to export a copy.", "Parcelele tale s-au schimbat. Atinge ca să exporți o copie.");
		Notifier.copy(ctx, NOTICE, title, body);
		Log.i(ctx, "NOTIF", title + " · " + body);
	}

	/** The parcels left out of the export by hand (chosen in the window; none at first). */
	static final java.util.Set<Long> off = new java.util.HashSet<Long>();

	/** What the automatic copy holds: as sel(), without the trial parcels PROBĂ (Viorel 30.12). */
	static Backup.Sel autoSel() {
		Backup.Sel s = sel();
		s.noProbe = true;
		return s;
	}

	/** Parcels that are the farmer's own (the trial ones left out). */
	private static boolean ownParcels(Context ctx) {
		for (Parcels.Parcel x : Parcels.real(ctx)) if (!ProbeParcels.is(x.id)) return true;
		return false;
	}

	/** What the export by hand holds. */
	static Backup.Sel chosen() {
		Backup.Sel s = sel();
		s.offParcels.addAll(off);
		return s;
	}

	/** The automatic copy, when it is due (off the main thread). */
	static synchronized void run(Context ctx) {
		SharedPreferences p = Fetcher.prefs(ctx);
		long now = System.currentTimeMillis();
		// with no copy in the folder yet, the first one is made at once
		boolean none = copies(ctx).isEmpty();
		if (freq(ctx) == 0 || !none && !due(freq(ctx), p.getLong(LAST, 0), now) || !ownParcels(ctx)) return;
		try {
			String text = Backup.export(ctx, autoSel()), h = hash(text);
			// nothing new since the last copy: that one is still the whole data
			if (!none && p.getString(ERR, "").length() == 0 && h.equals(p.getString(HASH, ""))) return;
			write(ctx, text, now);
			p.edit().putLong(LAST, now).putString(HASH, h).remove(ERR).apply();
			Log.i(ctx, "EXPORT", "copie automată a parcelelor făcută (" + text.length() + " caractere)");
		} catch (Exception e) {
			p.edit().putString(ERR, new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.US).format(new java.util.Date(now))).apply();
			Log.e(ctx, "EXPORT", "copia automată a parcelelor", e);
		}
	}

	/** Writes the new copy whole (a half-written one never takes the place of a good one), then drops the older ones. */
	private static void write(Context ctx, String text, long now) throws Exception {
		java.io.File d = dir(ctx), tmp = new java.io.File(d, "nou.tmp"), f = new java.io.File(d, fileName(now));
		OutputStream out = new java.io.FileOutputStream(tmp);
		try {
			out.write(text.getBytes("UTF-8"));
		} finally {
			out.close();
		}
		if (!tmp.renameTo(f)) throw new java.io.IOException("copia nu s-a putut scrie");
		List<String> names = new ArrayList<String>();
		for (java.io.File x : copies(ctx)) names.add(x.getName());
		for (String n : old(names)) if (!new java.io.File(d, n).delete()) Log.w(ctx, "EXPORT", "o copie veche nu s-a șters: " + n);
	}

	// --- The window ------------------------------------------------------------------------------

	/** What the window asks of the screens of the phone. */
	interface Host {
		void save();

		void share();

		/** The copy goes to the Google Drive app of the phone (Viorel 26.12: an export there, not an automatic save). */
		void drive();

		/** One of the app's own copies, or (null) a file picked by the farmer. */
		void restore(java.io.File copy);

		/** v3.030.04: a copy the farmer saved (the address was kept when it was saved). */
		void restoreUri(android.net.Uri copy);

		/** v3.030.05: the window to allow the folder of the copies. */
		void pickFolder();

		void all();

		/** A copy by itself may be due (a new frequency). */
		void changed();
	}

	private static UiKit.Sheet sheet;

	/** Back: closes the window on top (the list of parcels goes back to the copy window). */
	static boolean closeSheet() {
		if (sheet == null || !sheet.open()) return false;
		sheet.close();
		return true;
	}

	/** Removes the window without going anywhere. */
	private static void drop() {
		if (sheet == null) return;
		sheet.onClose = null;
		closeSheet();
		sheet = null;
		picking = false;
	}

	private static boolean picking, main;

	static boolean open() {
		return !picking && sheet != null && sheet.open();
	}

	static void show(final Activity a, final UiKit k, final FrameLayout root, final Host host) {
		// v3.030.02 (Viorel 30.12): built again (a new frequency, a copy made), the window stays where it was
		final boolean again = sheet != null && sheet.open() && main;
		final int keepY = again ? sheet.scrollY() : 0;
		drop();
		main = true;
		SharedPreferences p = Fetcher.prefs(a);
		sheet = k.new Sheet(root, "transfer", Tr.t("Backup copy", "Copie de rezervă"));
		sheet.full = true;
		LinearLayout c = k.col();
		int parcels = Parcels.real(a).size();
		long last = Math.max(p.getLong(LAST, 0), p.getLong(SENT, 0));
		int red = k.dark ? k.warnR : 0xFFB3261E, amber = k.dark ? k.warnO : 0xFF9A4D00;

		LinearLayout state = k.cardBox();
		state.addView(k.text((parcels == 1 ? Tr.t("1 parcel", "1 parcelă") : parcels + " " + Tr.t("parcels", "parcele")) + " · "
				+ Tr.t("crops, history, bin", "culturi, istoric, coș"), 16, k.ink, true));
		state.addView(k.text(last == 0 ? Tr.t("No copy yet.", "Nicio copie încă.")
				: Tr.t("Last copy: ", "Ultima copie: ") + new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.US).format(new java.util.Date(last)), 14, k.dim, false),
				k.lp(-1, -2, 4));
		if (p.getString(ERR, "").length() > 0) state.addView(k.text(Tr.t("The automatic copy of {1} failed. Export a copy by hand.",
				"Copia automată din {1} nu a reușit. Exportă o copie cu mâna.").replace("{1}", p.getString(ERR, "")), 14, red, true), k.lp(-1, -2, 4));
		c.addView(Tour.mark(state, "bk_last"), k.lp(-1, -2, 4));

		c.addView(k.caps(Tr.t("Copy now", "Copie acum")));
		final List<Parcels.Parcel> list = Parcels.real(a);
		if (list.size() > 1) {
			int in = chosenCount(list);
			// v3.030.02 (Viorel 30.12): "Data selection", set apart, with the number of parcels under it
			LinearLayout pick = k.col();
			TextView choose = button(k, Tr.t("Data selection", "Selecție date") + " ›", false, new Runnable() {
				public void run() {
					showPick(a, k, root, host);
				}
			});
			android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
			ring.setColor(Glass.alpha(k.accent, 0.16f));
			ring.setCornerRadius(k.px(24));
			ring.setStroke(k.px(2), k.accent);
			choose.setBackground(ring);
			pick.addView(choose, k.lp(-2, -2, 0));
			TextView count = k.text(in == list.size() ? Tr.t("All parcels ({1})", "Toate parcelele ({1})").replace("{1}", "" + in)
					: Tr.t("{1} of {2} parcels", "{1} din {2} parcele").replace("{1}", "" + in).replace("{2}", "" + list.size()), 13, k.dim, false);
			count.setPadding(k.px(20), 0, 0, 0);
			pick.addView(count, k.lp(-1, -2, 4));
			c.addView(Tour.mark(pick, "bk_what"), k.lp(-1, -2, 0));
			((LinearLayout.LayoutParams) pick.getLayoutParams()).bottomMargin = k.px(10);
		}
		c.addView(button(k, Tr.t("Save a copy", "Salvează o copie"), true, new Runnable() {
			public void run() {
				host.save();
			}
		}), k.lp(-2, -2, 0));
		Tour.mark(c.getChildAt(c.getChildCount() - 1), "bk_save");
		c.addView(button(k, Tr.t("Export to Google Drive", "Exportă în Google Drive"), false, new Runnable() {
			public void run() {
				host.drive();
			}
		}), k.lp(-2, -2, 8));
		Tour.mark(c.getChildAt(c.getChildCount() - 1), "bk_drive");
		c.addView(TextSize.fixed(k.text(Tr.t("The Google Drive app opens: choose or make the folder, then Save.",
				"Se deschide aplicația Google Drive: alegi sau creezi folderul, apoi Salvează."), 13, k.dim, false), 13), k.lp(-1, -2, 4));
		c.addView(button(k, Tr.t("Send a copy", "Trimite o copie"), false, new Runnable() {
			public void run() {
				host.share();
			}
		}), k.lp(-2, -2, 8));
		Tour.mark(c.getChildAt(c.getChildCount() - 1), "bk_send");

		c.addView(k.caps(Tr.t("Automatic copy and reminder", "Copie automată și amintire")));
		final int freq = freq(a);
		String[] f = { Tr.t("Off", "Oprită"), Tr.t("Every 14 days", "La 14 zile"), Tr.t("Monthly", "Lunar"), Tr.t("Every 2 months", "La 2 luni") };
		boolean[] on = new boolean[f.length];
		on[freq] = true;
		c.addView(k.chipsWrap(f, on, false, new UiKit.Pick() {
			public void pick(int i) {
				Fetcher.prefs(a).edit().putInt(FREQ, i < 0 ? freq : i).apply();
				Log.i(a, "EXPORT", "copie automată: frecvența " + (i < 0 ? freq : i));
				show(a, k, root, host);
				host.changed();
			}
		}), k.lp(-1, -2, 0));
		Tour.mark(c.getChildAt(c.getChildCount() - 1), "bk_auto");
		if (freq > 0) {
			c.addView(TextSize.fixed(k.text(Tr.t("At this interval the app reminds you to export a copy, if the data changed.",
					"La acest interval aplicația îți amintește să exporți o copie, dacă datele s-au schimbat."), 13, k.dim, false), 13), k.lp(-1, -2, 8));
			c.addView(TextSize.fixed(k.text(Tr.t("The app keeps the last 4 automatic copies by itself. They are lost if the app is removed: export one now and then.",
					"Aplicația păstrează singură ultimele 4 copii automate. Se pierd dacă ștergi aplicația: exportă din când în când.") + " " + Tr.t("The trial parcels (PROBĂ) are not in the automatic copies; a copy you make yourself keeps them.", "Parcelele de probă (PROBĂ) nu intră în copiile automate; o copie făcută de tine le păstrează."), 13, k.dim, false), 13), k.lp(-1, -2, 8));
		}

		c.addView(k.caps(Tr.t("Import", "Import")));
		c.addView(button(k, Tr.t("Import from a copy", "Importă dintr-o copie"), false, new Runnable() {
			public void run() {
				showRestore(a, k, root, host);
			}
		}), k.lp(-2, -2, 0));
		Tour.mark(c.getChildAt(c.getChildCount() - 1), "bk_import");
		c.addView(TextSize.fixed(k.text(Tr.t("At import you choose: Add keeps what you have, Replace makes it as in the copy.",
				"La import alegi: „Adaugă” păstrează ce ai, „Înlocuiește” face ca în copie."), 13, k.dim, false), 13), k.lp(-1, -2, 8));
		TextView all = k.text(Tr.t("Export / Import: towns and settings too ›", "Export / Import: și localități, setări ›"), 15, k.accent, true);
		all.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
		all.setMinHeight(k.px(48));
		all.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				drop();
				host.all();
			}
		});
		c.addView(Tour.mark(all, "bk_all"), k.lp(-2, -2, 6));
		sheet.tour(WinTours.backup());
		sheet.show(c);
		if (again) sheet.stay(keepY);
	}

	private static int chosenCount(List<Parcels.Parcel> list) {
		int n = 0;
		for (Parcels.Parcel x : list) if (!off.contains(x.id)) n++;
		return n;
	}

	/** v2.362 (Viorel 26.12): which parcels the export holds: one row each, the tick at the right; a tap changes only the
	 *  tick (the list does not move), and Done stays at the bottom. */
	static void showPick(final Activity a, final UiKit k, final FrameLayout root, final Host host) {
		drop();
		final List<Parcels.Parcel> list = Parcels.real(a);
		sheet = k.new Sheet(root, "parcel", Tr.t("Which parcels", "Ce parcele"));
		sheet.full = true;
		picking = true;
		main = false;
		final LinearLayout c = k.col();
		final List<View> ticks = new ArrayList<View>();
		final TextView done = k.button("", true);
		final Runnable state = new Runnable() {
			public void run() {
				int n = chosenCount(list);
				for (int i = 0; i < ticks.size(); i++) {
					ticks.get(i).setSelected(i == 0 ? n == list.size() : !off.contains(list.get(i - 1).id));
					ticks.get(i).invalidate();
				}
				done.setText(n == 0 ? Tr.t("Choose at least one parcel", "Alege cel puțin o parcelă")
						: Tr.t("Done · {1} chosen", "Gata · {1} alese").replace("{1}", "" + n));
				done.setEnabled(n > 0);
				done.setAlpha(n > 0 ? 1 : 0.5f);
			}
		};
		c.addView(pickRow(k, Tr.t("All parcels", "Toate parcelele"), true, ticks, new Runnable() {
			public void run() {
				boolean all = chosenCount(list) == list.size();
				off.clear();
				if (all) for (Parcels.Parcel x : list) off.add(x.id);
				state.run();
			}
		}));
		for (final Parcels.Parcel x : list) c.addView(pickRow(k, x.name, false, ticks, new Runnable() {
			public void run() {
				if (!off.remove(x.id)) off.add(x.id);
				state.run();
			}
		}));
		done.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				closeSheet();
			}
		});
		state.run();
		// v3.030.02: as wide as its words, at the right
		done.setPadding(k.px(22), done.getPaddingTop(), k.px(22), done.getPaddingBottom());
		LinearLayout foot = k.col();
		foot.setGravity(android.view.Gravity.RIGHT);
		foot.addView(done, new LinearLayout.LayoutParams(-2, -2));
		Tour.mark(done, "wp_ok");
		sheet.footer = foot;
		sheet.onClose = new Runnable() {
			public void run() {
				if (chosenCount(list) == 0) off.clear(); // none chosen is not a copy: all, as before
				picking = false;
				show(a, k, root, host);
			}
		};
		sheet.one = true;
		Tour.mark(c, "wp_list");
		sheet.tour(WinTours.whichParcels());
		sheet.show(c);
	}

	/** One row of the list: the name, and a tick box at the right. */
	private static View pickRow(final UiKit k, String name, boolean bold, List<View> ticks, final Runnable tap) {
		LinearLayout r = k.row();
		r.setMinimumHeight(k.px(52));
		r.setPadding(k.px(4), k.px(6), k.px(4), k.px(6));
		r.addView(k.text(name, 16, k.ink, bold), new LinearLayout.LayoutParams(0, -2, 1));
		final View box = new View(r.getContext()) {
			@Override
			protected void onDraw(android.graphics.Canvas c) {
				float w = getWidth(), s = k.px(2);
				android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
				p.setColor(isSelected() ? k.ink : k.dim);
				p.setStrokeWidth(s);
				p.setStyle(isSelected() ? android.graphics.Paint.Style.FILL_AND_STROKE : android.graphics.Paint.Style.STROKE);
				c.drawRoundRect(new android.graphics.RectF(s, s, w - s, w - s), k.px(6), k.px(6), p);
				if (isSelected()) UiKit.icon(c, "check", w / 2, w / 2, k.px(18), k.page);
			}
		};
		LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(k.px(26), k.px(26));
		bl.leftMargin = k.px(12);
		r.addView(box, bl);
		ticks.add(box);
		r.setAccessibilityDelegate(new View.AccessibilityDelegate() {
			@Override
			public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
				super.onInitializeAccessibilityNodeInfo(host, info);
				info.setClassName("android.widget.CheckBox");
				info.setCheckable(true);
				info.setChecked(box.isSelected());
			}
		});
		r.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				tap.run();
			}
		});
		return r;
	}

	/** The Import window again (after the folder was chosen). */
	static void showRestoreAgain(Activity a, UiKit k, FrameLayout root, Host host) {
		if (host != null) showRestore(a, k, root, host);
	}

	/** The app's own copies (a tap asks Add or Replace), and a file from elsewhere. */
	static void showRestore(final Activity a, final UiKit k, final FrameLayout root, final Host host) {
		drop();
		main = false;
		sheet = k.new Sheet(root, "transfer", Tr.t("Import from a copy", "Importă dintr-o copie"));
		sheet.full = true;
		LinearLayout c = k.col();
		// Viorel 30.12: each group is one block, so a wide screen never splits it between two columns
		LinearLayout g1 = k.col(), g2 = k.col(), g3 = k.col();
		List<java.io.File> mine = copies(a);
		g1.addView(k.caps(Tr.t("Automatic copies", "Copii automate")));
		if (mine.isEmpty()) g1.addView(k.text(Tr.t("No copy yet.", "Nicio copie încă."), 14, k.dim, false), k.lp(-1, -2, 0));
		java.text.SimpleDateFormat show = new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.US);
		for (int i = 0; i < mine.size(); i++) {
			final java.io.File f = mine.get(i);
			g1.addView(button(k, show.format(new java.util.Date(f.lastModified())), false, new Runnable() { // v3.030.04: none is picked beforehand, a tap imports that one
				public void run() {
					drop();
					host.restore(f);
				}
			}), k.lp(-2, -2, i == 0 ? 0 : 8));
		}
		// v3.030.05 (Viorel 30.12): the copies of the farmer: the ones the app remembers, and (once the folder is allowed) all of the folder
		final List<Mine> saved = mine(a);
		fillYours(a, k, host, g2, saved, null);
		if (tree(a) != null) {
			final LinearLayout box = g2;
			new Thread(new Runnable() {
				public void run() {
					final Scan found = scan(a.getApplicationContext());
					a.runOnUiThread(new Runnable() {
						public void run() {
							if (sheet == null || box.getParent() == null || a.isFinishing()) return;
							fillYours(a, k, host, box, saved, found);
						}
					});
				}
			}).start();
		}
		g3.addView(k.caps(Tr.t("From elsewhere", "Din altă parte")));
		g3.addView(TextSize.fixed(k.text(Tr.t("Another file: the window opens where you saved the last copy. A copy from Google Drive: in the window that opens, tap the menu and choose Drive.",
				"Alt fișier: fereastra se deschide unde ai salvat ultima copie. O copie din Google Drive: în fereastra care se deschide, atinge meniul și alege Drive."), 13, k.dim, false), 13), k.lp(-1, -2, 0));
		g3.addView(button(k, Tr.t("Choose a file", "Alege un fișier"), false, new Runnable() {
			public void run() {
				host.restore(null);
			}
		}), k.lp(-2, -2, 8));
		c.addView(Tour.mark(g1, "im_auto"), k.lp(-1, -2, 0));
		c.addView(Tour.mark(g2, "im_mine"), k.lp(-1, -2, 0));
		c.addView(Tour.mark(g3, "im_file"), k.lp(-1, -2, 0));
		TextView back = k.text(Tr.t("‹ Backup copy", "‹ Copie de rezervă"), 15, k.accent, true);
		back.setGravity(android.view.Gravity.CENTER);
		back.setMinHeight(k.px(48));
		back.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				show(a, k, root, host);
			}
		});
		c.addView(back, k.lp(-1, -2, 6));
		sheet.tour(WinTours.importCopy());
		sheet.show(c);
	}

	/** "Your copies": what the app remembers and what the allowed folder holds, together, the newest first. */
	private static void fillYours(final Activity a, final UiKit k, final Host host, LinearLayout g, List<Mine> saved, Scan found) {
		g.removeAllViews();
		List<Found> all = new ArrayList<Found>();
		java.util.Set<String> seen = new java.util.HashSet<String>();
		if (found != null) for (Found f : found.list) if (seen.add(f.id)) all.add(f);
		for (Mine m : saved) {
			String id;
			try {
				id = android.os.Build.VERSION.SDK_INT >= 19 ? android.provider.DocumentsContract.getDocumentId(m.uri) : m.uri.toString();
			} catch (Exception e) {
				id = m.uri.toString();
			}
			if (!seen.add(id)) continue;
			Found f = new Found();
			f.uri = m.uri;
			f.id = id;
			f.name = m.name;
			f.at = m.at;
			f.parcels = m.parcels;
			all.add(f);
		}
		Collections.sort(all, new java.util.Comparator<Found>() {
			public int compare(Found x, Found y) {
				return x.at == y.at ? 0 : x.at < y.at ? 1 : -1;
			}
		});
		boolean lost = found != null && found.lost;
		if (all.isEmpty() && !lost) {
			g.setVisibility(View.GONE);
			return;
		}
		g.setVisibility(View.VISIBLE);
		g.addView(k.caps(Tr.t("Your copies", "Copiile tale")));
		for (int i = 0; i < all.size(); i++) {
			final Found f = all.get(i);
			g.addView(twoLines(k, copyText(f.name, f.at, f.parcels), new Runnable() {
				public void run() {
					drop();
					host.restoreUri(f.uri);
				}
			}), k.lp(-2, -2, i == 0 ? 0 : 8));
		}
		if (lost) {
			g.addView(k.text(Tr.t("The folder of the copies cannot be reached any more.", "Folderul copiilor nu mai poate fi citit."), 13, k.dim, false), k.lp(-1, -2, all.isEmpty() ? 0 : 10));
			g.addView(button(k, Tr.t("Choose the folder", "Alege folderul"), false, new Runnable() {
				public void run() {
					host.pickFolder();
				}
			}), k.lp(-2, -2, 8));
		}
	}

	/** A button of two lines (the name, then the time and the parcels) as wide as its words; when a line does not fit, the letters get smaller. */
	private static TextView twoLines(UiKit k, String text, final Runnable run) {
		final TextView proto = k.button(text, false);
		TextView b = new TextView(k.a) {
			@Override
			protected void onMeasure(int w, int h) {
				float size = getTextSize(), floor = size * 0.5f;
				int avail = View.MeasureSpec.getSize(w) - getPaddingLeft() - getPaddingRight();
				android.text.TextPaint p = new android.text.TextPaint(getPaint());
				String[] lines = getText().toString().split("\\n");
				if (avail > 0) {
					boolean fits = false;
					for (; size >= floor && !fits; size *= 0.94f) {
						p.setTextSize(size);
						fits = true;
						for (String l : lines) fits &= p.measureText(l) <= avail;
					}
					if (fits) setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size / 0.94f);
				}
				super.onMeasure(w, h);
			}
		};
		b.setText(text);
		b.setMaxLines(2);
		b.setEllipsize(android.text.TextUtils.TruncateAt.END);
		b.setTextColor(proto.getTextColors());
		b.setTypeface(proto.getTypeface());
		b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, proto.getTextSize());
		b.setGravity(proto.getGravity());
		b.setMinHeight(proto.getMinHeight());
		b.setBackground(proto.getBackground());
		b.setPadding(k.px(20), k.px(6), k.px(20), k.px(6));
		b.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				run.run();
			}
		});
		return b;
	}

	private static TextView button(UiKit k, String text, boolean filled, final Runnable run) {
		TextView b = k.button(text, filled);
		// v3.030.02 (Viorel 30.12): a button is only as wide as its words; two lines at a very large text
		b.setPadding(k.px(20), k.px(4), k.px(20), k.px(4));
		b.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				run.run();
			}
		});
		return b;
	}
}
