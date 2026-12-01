package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Intent;

import ro.meteoalarm.android.core.Tr;

/**
 * v2.280 (Viorel 01.12): Export / Import, moved from ⚙︎ › Sistem și suport to the Parcels page.
 * The window, the Export choices, Save / Share and the Import of a file, for any activity: the
 * activity passes its results here (result()).
 */
final class DataPorter {
	private final Activity a;
	private final boolean dark;
	private final int reqSave, reqOpen;
	/** Run after an import (the activity starts again with the data of the file). */
	private final Runnable imported;

	DataPorter(Activity a, boolean dark, int reqSave, int reqOpen, Runnable imported) {
		this.a = a;
		this.dark = dark;
		this.reqSave = reqSave;
		this.reqOpen = reqOpen;
		this.imported = imported;
	}

	/** True when the result was one of this window's (the file to save to, or the file to import). */
	boolean result(int code, int res, Intent data) {
		if (code != reqSave && code != reqOpen) return false;
		if (res == Activity.RESULT_OK && data != null && data.getData() != null) {
			if (code == reqSave) saveData(data.getData());
			else openData(data.getData());
		}
		return true;
	}

	private void toast(String t) {
		android.widget.Toast.makeText(a, t, android.widget.Toast.LENGTH_SHORT).show();
	}

	private void toast(String t, int ms) {
		android.widget.Toast.makeText(a, t, ms > 2500 ? android.widget.Toast.LENGTH_LONG : android.widget.Toast.LENGTH_SHORT).show();
	}

	private BackupPanel backupPanel() {
		return new BackupPanel(a, dark, android.graphics.Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Regular.ttf"),
				android.graphics.Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Bold.ttf"), null);
	}

	/** v2.285 (Viorel 01.12): the parcels whose crops and history go into the file too (their own crop files). */
	private int withHistory() {
		int n = 0;
		for (Parcels.Parcel x : Parcels.all(a)) {
			for (String f : CropStore.files(x.id)) {
				String t = Fetcher.read(a, f);
				if (t != null && t.trim().length() > 0) {
					n++;
					break;
				}
			}
		}
		return n;
	}

	/** ⚙︎ › Export / Import (Viorel 2026-11-10): Save or Share this phone's data, or Import a file. */
	void open() {
		Log.i(a, "EXPORT", "fereastra Export / Import");
		// v2.140 (Viorel): the app's own matte window, not the phone's dialog.
		int[] n = Backup.counts(a, null);
		String[][] rows = { { Tr.t("Towns", "Localități"), String.valueOf(n[0]) }, { Tr.t("Favourites", "Favorite"), String.valueOf(n[1]) },
				{ Tr.t("Parcels", "Parcele"), String.valueOf(n[2]) }, { Tr.t("Crops and history", "Culturi și istoric"), String.valueOf(withHistory()) },
				{ Tr.t("Settings", "Setări"), n[3] > 0 ? "✓" : "—" } };
		Ask.show(a, dark, Tr.t("Export / Import", "Export / Import"), Tr.t("Moves your towns, favourites, parcels and settings to another device through a file.",
				"Mută localitățile, favoritele, parcelele și setările pe alt dispozitiv, printr-un fișier."), rows, Tr.t("Export", "Export"), Tr.t("Import", "Import"), true, -1,
				new Ask.Pick() {
					public void pick(int b) {
						if (b == 1) {
							exportPanel();
							return;
						}
						Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
						try {
							a.startActivityForResult(i, reqOpen);
						} catch (Exception e) {
							Log.e(a, "IMPORT", "alegere fișier", e);
						}
					}
				});
	}

	/** v2.120: what the next Save writes (chosen in the Export window). */
	private Backup.Sel exportSel = Backup.Sel.all();

	/** v2.120 (Viorel): the Export window with a switch for each kind of data. */
	private void exportPanel() {
		Log.i(a, "EXPORT", "fereastra Export");
		backupPanel().export(new BackupPanel.Done() {
			public void run(Backup.Sel sel, int b) {
				exportSel = sel;
				StringBuilder on = new StringBuilder();
				for (boolean x : sel.on) on.append(x ? '1' : '0');
				Log.i(a, "EXPORT", "ales " + on + ", fără " + sel.offTowns.size() + " localități și " + sel.offParcels.size() + " parcele");
				if (b == 2) {
					shareData();
					return;
				}
				Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
						.putExtra(Intent.EXTRA_TITLE, Backup.fileName());
				try {
					a.startActivityForResult(i, reqSave);
				} catch (Exception e) {
					Log.e(a, "EXPORT", "salvare", e);
				}
			}
		});
	}

	/** The file through the phone's share menu: WhatsApp, e-mail, Google Drive, Bluetooth… */
	private void shareData() {
		java.io.File f = Backup.exportFile(a, exportSel);
		if (f == null) { toast(Tr.t("Could not save", "Nu s-a putut salva")); return; }
		Log.i(a, "EXPORT", "trimis " + f.getName() + " " + f.length() + " B");
		android.net.Uri u = ApkProvider.dataUri(f.getName());
		Intent send = new Intent(Intent.ACTION_SEND).setType("application/json")
				.putExtra(Intent.EXTRA_STREAM, u)
				.putExtra(Intent.EXTRA_SUBJECT, "Meteo Alarm — " + Tr.t("Export / Import", "Export / Import"))
				.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
		send.setClipData(android.content.ClipData.newRawUri(f.getName(), u));
		try {
			a.startActivity(Intent.createChooser(send, Tr.t("Share", "Trimite")));
		} catch (Exception e) {
			Log.e(a, "EXPORT", "trimitere", e);
		}
	}

	private void saveData(android.net.Uri where) {
		try {
			java.io.OutputStream out = a.getContentResolver().openOutputStream(where);
			out.write(Backup.export(a, exportSel).getBytes("UTF-8"));
			out.close();
			Log.i(a, "EXPORT", "salvat pe telefon");
			toast(Tr.t("Saved: ", "Salvată: ") + Backup.fileName(), 2500);
		} catch (Exception e) {
			Log.e(a, "EXPORT", "salvare", e);
			toast(Tr.t("Could not save", "Nu s-a putut salva"));
		}
	}

	/** Reads the picked file and asks Add or Replace. */
	private void openData(android.net.Uri from) {
		org.json.JSONObject o = null;
		try {
			java.io.InputStream in = a.getContentResolver().openInputStream(from);
			java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
			byte[] buf = new byte[8192];
			int n;
			while ((n = in.read(buf)) > 0 && b.size() < 4 * 1024 * 1024) b.write(buf, 0, n);
			in.close();
			o = Backup.read(b.toString("UTF-8"));
		} catch (Exception e) {
			Log.e(a, "IMPORT", "citire", e);
		}
		if (o == null) {
			Log.i(a, "IMPORT", "fișierul nu e un export Meteo Alarm");
			toast(Tr.t("This file is not a Meteo Alarm export.", "Acest fișier nu este un export Meteo Alarm."), 3000);
			return;
		}
		final org.json.JSONObject data = o;
		String when = new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.US).format(new java.util.Date(o.optLong("time")));
		Log.i(a, "IMPORT", "fișier din " + when + ", " + o.optString("device") + ", " + o.optString("version"));
		backupPanel().imports(o, when + " · " + o.optString("device") + " · " + o.optString("version").replace("Meteo Alarm Android ", ""), new BackupPanel.Done() {
			public void run(Backup.Sel sel, int b) {
				imported(data, b == 2, sel);
			}
		});
	}

	private void imported(org.json.JSONObject o, boolean replace, Backup.Sel sel) {
		Backup.apply(a, o, replace, sel);
		android.widget.Toast.makeText(a, Tr.t("Imported", "Importat"), android.widget.Toast.LENGTH_SHORT).show();
		Widget.show(a);
		// Again from the start: the town lists, the theme and the language as in the file.
		if (imported != null) imported.run();
	}

}
