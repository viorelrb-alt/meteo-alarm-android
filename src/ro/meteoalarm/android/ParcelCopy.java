package ro.meteoalarm.android;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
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
 * and the bin), in the same file as Export. By hand (Save, Share) and by itself, as often as the farmer chooses, into a
 * folder (the last 4 copies are kept). A copy is made
 * only when the data changed since the last one, and never when there is no parcel.
 */
final class ParcelCopy {
	/** 0 off, 1 every 14 days (the default), 2 monthly, 3 every two months (Viorel 26.12). */
	static final String FREQ = "bkpFreq", TREE = "bkpTree", FILE = "bkpFile", PLACE = "bkpPlace", LAST = "bkpLast", HASH = "bkpHash", ERR = "bkpErr";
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

	static String fileName(long at) {
		return PREFIX + new java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US).format(new java.util.Date(at)) + ".json";
	}

	static int freq(Context ctx) {
		return Fetcher.prefs(ctx).getInt(FREQ, 1);
	}

	/** True when a place for the automatic copies was chosen. */
	static boolean hasPlace(Context ctx) {
		SharedPreferences p = Fetcher.prefs(ctx);
		return p.getString(TREE, "").length() > 0 || p.getString(FILE, "").length() > 0;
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
		for (String n : names) if (n != null && n.startsWith(PREFIX) && n.endsWith(".json")) ours.add(n);
		Collections.sort(ours, Collections.reverseOrder());
		return ours.size() <= KEEP ? new ArrayList<String>() : new ArrayList<String>(ours.subList(KEEP, ours.size()));
	}

	// --- The reminder to export (Viorel 26.12: a notification and a box in the menu) ---------------

	/** The last export by hand (Save, Google Drive, Send) and what it held; the last notification. */
	static final String SENT = "bkpSent", SENT_HASH = "bkpSentHash", ASKED = "bkpAsked", SINCE = "bkpSince";
	static final int NOTICE = 0x300000;

	/** An export by hand was made: the reminder goes. An export of only some parcels does not count. */
	static void sent(Context ctx, Backup.Sel used) {
		if (!used.on[Backup.PARCELS] || !used.on[Backup.CROPS] || !used.offParcels.isEmpty()) return;
		try {
			Fetcher.prefs(ctx).edit().putLong(SENT, System.currentTimeMillis()).putString(SENT_HASH, hash(Backup.export(ctx, sel()))).remove(SINCE).apply();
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
		if (!p.getBoolean("farmer", false) || Parcels.all(ctx).isEmpty() || !due(freq(ctx), p.getLong(SENT, 0), now)) return false;
		try {
			if (hash(Backup.export(ctx, sel())).equals(p.getString(SENT_HASH, ""))) return false;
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
		if (!hasPlace(ctx) || !due(freq(ctx), p.getLong(LAST, 0), now) || Parcels.all(ctx).isEmpty()) return;
		try {
			String text = Backup.export(ctx, sel()), h = hash(text);
			// nothing new since the last copy: that one is still the whole data
			if (p.getLong(LAST, 0) > 0 && p.getString(ERR, "").length() == 0 && h.equals(p.getString(HASH, ""))) return;
			write(ctx, text, now);
			p.edit().putLong(LAST, now).putString(HASH, h).remove(ERR).apply();
			Log.i(ctx, "EXPORT", "copie automată a parcelelor făcută (" + text.length() + " caractere)");
		} catch (Exception e) {
			p.edit().putString(ERR, new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.US).format(new java.util.Date(now))).apply();
			Log.e(ctx, "EXPORT", "copia automată a parcelelor", e);
		}
	}

	private static void write(Context ctx, String text, long now) throws Exception {
		SharedPreferences p = Fetcher.prefs(ctx);
		ContentResolver cr = ctx.getContentResolver();
		String tree = p.getString(TREE, "");
		if (tree.length() == 0) {
			put(cr, Uri.parse(p.getString(FILE, "")), text);
			return;
		}
		Uri t = Uri.parse(tree);
		Uri dir = DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t));
		Uri doc = DocumentsContract.createDocument(cr, dir, "application/json", fileName(now));
		if (doc == null) throw new java.io.IOException("fișierul nu s-a putut crea");
		put(cr, doc, text);
		// the older copies go, the last KEEP stay
		try {
			Cursor c = cr.query(DocumentsContract.buildChildDocumentsUriUsingTree(t, DocumentsContract.getTreeDocumentId(t)),
					new String[] { DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME }, null, null, null);
			if (c == null) return;
			java.util.Map<String, String> ids = new java.util.HashMap<String, String>();
			while (c.moveToNext()) ids.put(c.getString(1), c.getString(0));
			c.close();
			for (String n : old(new ArrayList<String>(ids.keySet())))
				DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(t, ids.get(n)));
		} catch (Exception e) {
			Log.e(ctx, "EXPORT", "copiile vechi ale parcelelor", e); // the new copy is made
		}
	}

	private static void put(ContentResolver cr, Uri u, String text) throws Exception {
		OutputStream out = cr.openOutputStream(u, "wt");
		if (out == null) throw new java.io.IOException("fișierul nu se deschide");
		try {
			out.write(text.getBytes("UTF-8"));
		} finally {
			out.close();
		}
	}

	/** The place was chosen (URI with the permissions of FLAGS): a folder or one file. The first copy follows. */
	static void place(Context ctx, Uri uri, int flags, boolean folder) {
		try {
			ctx.getContentResolver().takePersistableUriPermission(uri, flags & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
		} catch (Exception e) {
			Log.e(ctx, "EXPORT", "permisiunea pentru locul copiilor", e);
		}
		String name = null;
		try {
			Uri doc = folder ? DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri)) : uri;
			Cursor c = ctx.getContentResolver().query(doc, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null);
			if (c != null) {
				if (c.moveToFirst()) name = c.getString(0);
				c.close();
			}
		} catch (Exception e) {
			// the place shows without its name
		}
		if (name == null) name = folder ? Tr.t("the chosen folder", "dosarul ales") : Tr.t("the chosen file", "fișierul ales");
		Fetcher.prefs(ctx).edit().putString(folder ? TREE : FILE, uri.toString()).remove(folder ? FILE : TREE).putString(PLACE, name).putLong(LAST, 0)
				.remove(HASH).remove(ERR).apply();
		Log.i(ctx, "EXPORT", "locul copiilor automate ales: " + (folder ? "dosar" : "fișier"));
	}

	// --- The window ------------------------------------------------------------------------------

	/** What the window asks of the screens of the phone. */
	interface Host {
		void save();

		void share();

		/** The copy goes to the Google Drive app of the phone (Viorel 26.12: an export there, not an automatic save). */
		void drive();

		void folder();

		void restore();

		void all();

		/** A copy by itself may be due (a new frequency). */
		void changed();
	}

	private static UiKit.Sheet sheet;

	static boolean closeSheet() {
		if (sheet != null && sheet.open()) {
			sheet.close();
			sheet = null;
			return true;
		}
		sheet = null;
		return false;
	}

	static boolean open() {
		return sheet != null && sheet.open();
	}

	static void show(final Activity a, final UiKit k, final FrameLayout root, final Host host) {
		closeSheet();
		SharedPreferences p = Fetcher.prefs(a);
		sheet = k.new Sheet(root, "transfer", Tr.t("Backup copy", "Copie de rezervă"));
		LinearLayout c = k.col();
		int parcels = Parcels.all(a).size();
		long last = Math.max(p.getLong(LAST, 0), p.getLong(SENT, 0));
		int red = k.dark ? k.warnR : 0xFFB3261E, amber = k.dark ? k.warnO : 0xFF9A4D00;

		LinearLayout state = k.cardBox();
		state.addView(k.text((parcels == 1 ? Tr.t("1 parcel", "1 parcelă") : parcels + " " + Tr.t("parcels", "parcele")) + " · "
				+ Tr.t("crops, history, bin", "culturi, istoric, coș"), 16, k.ink, true));
		state.addView(k.text(last == 0 ? Tr.t("No copy yet.", "Nicio copie încă.")
				: Tr.t("Last copy: ", "Ultima copie: ") + new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.US).format(new java.util.Date(last)), 14, k.dim, false),
				k.lp(-1, -2, 4));
		if (p.getString(ERR, "").length() > 0) state.addView(k.text(Tr.t("The automatic copy of {1} failed. Choose the place again.",
				"Copia automată din {1} nu a reușit. Alege din nou locul.").replace("{1}", p.getString(ERR, "")), 14, red, true), k.lp(-1, -2, 4));
		c.addView(state, k.lp(-1, -2, 4));

		c.addView(k.caps(Tr.t("Copy now", "Copie acum")));
		final List<Parcels.Parcel> list = Parcels.all(a);
		if (list.size() > 1) {
			String[] names = new String[list.size()];
			boolean[] in = new boolean[names.length];
			for (int i = 0; i < names.length; i++) {
				names[i] = list.get(i).name;
				in[i] = !off.contains(list.get(i).id);
			}
			c.addView(k.text(Tr.t("Which parcels:", "Ce parcele:"), 14, k.dim, false), k.lp(-1, -2, 0));
			c.addView(k.chipsWrap(names, in, true, new UiKit.Pick() {
				public void pick(int i) {
					long id = list.get(i).id;
					if (!off.remove(id) && off.size() < list.size() - 1) off.add(id);
					show(a, k, root, host);
				}
			}), k.lp(-1, -2, 4));
		}
		c.addView(button(k, Tr.t("Save a copy", "Salvează o copie"), true, new Runnable() {
			public void run() {
				host.save();
			}
		}), k.lp(-1, -2, 0));
		c.addView(button(k, Tr.t("Export to Google Drive", "Exportă în Google Drive"), false, new Runnable() {
			public void run() {
				host.drive();
			}
		}), k.lp(-1, -2, 8));
		c.addView(button(k, Tr.t("Send a copy", "Trimite o copie"), false, new Runnable() {
			public void run() {
				host.share();
			}
		}), k.lp(-1, -2, 8));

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
		if (freq > 0) {
			c.addView(k.text(Tr.t("At this interval the app reminds you to export a copy, if the data changed.",
					"La acest interval aplicația îți amintește să exporți o copie, dacă datele s-au schimbat."), 13, k.dim, false), k.lp(-1, -2, 8));
			c.addView(k.text(hasPlace(a) ? Tr.t("Saved in: ", "Se salvează în: ") + p.getString(PLACE, "")
					: Tr.t("Choose where it is saved, to start it.", "Alege unde se salvează, ca să pornească."), 14, hasPlace(a) ? k.ink : amber, !hasPlace(a)), k.lp(-1, -2, 10));
			c.addView(button(k, Tr.t("Choose a folder (keeps the last 4)", "Alege un dosar (păstrează ultimele 4)"), false, new Runnable() {
				public void run() {
					host.folder();
				}
			}), k.lp(-1, -2, 8));
			c.addView(k.text(Tr.t("Made when the app brings new weather or is opened, only if the data changed. These copies stay on the phone: send one elsewhere now and then.",
					"Se face când aplicația aduce vremea sau e deschisă, doar dacă datele s-au schimbat. Copiile acestea rămân în telefon: trimite din când în când una în altă parte."), 13, k.dim, false), k.lp(-1, -2, 8));
		}

		c.addView(k.caps(Tr.t("Restore", "Punere la loc")));
		c.addView(k.text(Tr.t("A copy from Google Drive: in the window that opens, tap ☰ and choose Drive.",
				"O copie din Google Drive: în fereastra care se deschide, atinge ☰ și alege Drive."), 13, k.dim, false), k.lp(-1, -2, 0));
		c.addView(button(k, Tr.t("Restore from a copy", "Pune la loc dintr-o copie"), false, new Runnable() {
			public void run() {
				host.restore();
			}
		}), k.lp(-1, -2, 8));
		TextView all = k.text(Tr.t("Towns and settings too: Export / Import ›", "Și localități, setări: Export / Import ›"), 15, k.accent, true);
		all.setGravity(android.view.Gravity.CENTER);
		all.setMinHeight(k.px(48));
		all.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				closeSheet();
				host.all();
			}
		});
		c.addView(all, k.lp(-1, -2, 6));
		sheet.show(c);
	}

	private static TextView button(UiKit k, String text, boolean filled, final Runnable run) {
		TextView b = k.button(text, filled);
		b.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				run.run();
			}
		});
		return b;
	}
}
