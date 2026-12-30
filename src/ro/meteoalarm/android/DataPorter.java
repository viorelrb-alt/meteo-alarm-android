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
		if (code == reqSave && picking) { // v3.030.05: the window of the folder of the copies (it uses the Save request code)
			picking = false;
			if (res == Activity.RESULT_OK && data != null && data.getData() != null) {
				ParcelCopy.keepTree(a, data.getData());
				if (!a.isFinishing() && kit != null && pickBack) ParcelCopy.showRestoreAgain(a, kit, root, host);
			} else Log.i(a, "EXPORT", "folderul copiilor: nu a fost ales");
			return true;
		}
		if (res == Activity.RESULT_OK && data != null && data.getData() != null) {
			if (code == reqSave) saveData(data.getData());
			else openData(data.getData());
		}
		return true;
	}

	// --- v2.360 (Viorel 26.12): the parcels' backup copies ------------------------------------------

	private UiKit kit;
	private android.widget.FrameLayout root;
	private ParcelCopy.Host host;
	/** True while the phone's window of the folder is open (it comes back with the Save request code). */
	private static boolean picking;
	/** The folder was asked for from the Import window: it opens again with the copies. */
	private static boolean pickBack;

	/** v3.030.05 (Viorel 30.12): the folder of the copies, allowed once: from then on Import lists all of them. */
	private void pickFolder(boolean back) {
		pickBack = back;
		Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
		android.net.Uri hint = ParcelCopy.treeHint(a);
		if (hint != null && android.os.Build.VERSION.SDK_INT >= 26) i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, hint);
		toast(Tr.t("Choose the folder of your copies, once: Import will show all of them.", "Alege folderul copiilor, o singură dată: Importul le arată pe toate."), 4000);
		picking = true;
		try {
			a.startActivityForResult(i, reqSave);
		} catch (Exception e) {
			picking = false;
			Log.e(a, "EXPORT", "alegerea folderului", e);
		}
	}
	/** The next Save is a parcels' copy (its name, and it counts as the last copy). */
	private static boolean copying;

	/** The window of the parcels' backup copies, over ROOT. */
	void backup(UiKit kit, android.widget.FrameLayout root) {
		this.kit = kit;
		this.root = root;
		Log.i(a, "EXPORT", "fereastra Copie de rezervă");
		host = new ParcelCopy.Host() {
			public void pickFolder() {
				DataPorter.this.pickFolder(true);
			}

			public void save() {
				copying = true;
				exportSel = ParcelCopy.chosen();
				start(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(ParcelCopy.MIME)
						.putExtra(Intent.EXTRA_TITLE, ParcelCopy.exportName(System.currentTimeMillis())), reqSave);
			}

			public void share() {
				exportSel = ParcelCopy.chosen();
				if (shareData()) copySent();
			}

			/** v3.030.04 (Viorel 30.12): straight into the Google Drive app (its window: folder, then Save); without Drive, the Send menu. */
			public void drive() {
				Log.i(a, "EXPORT", "export în Google Drive: aplicația Drive");
				exportSel = ParcelCopy.chosen();
				if (shareData("com.google.android.apps.docs")) copySent();
			}

			public void restore(java.io.File copy) {
				if (copy != null) openData(android.net.Uri.fromFile(copy));
				else {
					Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
					// v3.030.04 (Viorel 30.12): the window opens where the last copy was saved
					android.net.Uri where = ParcelCopy.lastSaved(a);
					if (where != null && android.os.Build.VERSION.SDK_INT >= 26) pick.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, where);
					start(pick, reqOpen);
				}
			}

			public void restoreUri(android.net.Uri copy) {
				openData(copy);
			}

			public void all() {
				open();
			}

			public void changed() {
				autoCopy();
			}
		};
		ParcelCopy.show(a, kit, root, host);
	}

	private void start(Intent i, int code) {
		try {
			a.startActivityForResult(i, code);
		} catch (Exception e) {
			Log.e(a, "EXPORT", "alegere fișier", e);
			toast(Tr.t("Could not save", "Nu s-a putut salva"));
		}
	}

	/** The automatic copy, if due, off the main thread; then the window shows its result. */
	private void autoCopy() {
		new Thread(new Runnable() {
			public void run() {
				ParcelCopy.run(a.getApplicationContext());
				a.runOnUiThread(new Runnable() {
					public void run() {
						refreshWindow();
					}
				});
			}
		}).start();
		refreshWindow();
	}

	private void refreshWindow() {
		if (!a.isFinishing() && ParcelCopy.open()) backup(kit, root);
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

	/** ⚙︎ › Export / Import (Viorel 2026-11-10): Save or Share this phone's data, or Import a file. */
	void open() {
		copying = false;
		Log.i(a, "EXPORT", "fereastra Export / Import");
		// v2.140 (Viorel): the app's own matte window, not the phone's dialog.
		int[] n = Backup.counts(a, null);
		String[][] rows = { { Tr.t("Towns", "Localități"), String.valueOf(n[0]) }, { Tr.t("Favourites", "Favorite"), String.valueOf(n[1]) },
				{ Tr.t("Parcels", "Parcele"), String.valueOf(n[2]) }, { Tr.t("Settings", "Setări"), n[3] > 0 ? "✓" : "—" } };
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
	// v3.030.04: kept for the whole process: the page may be built again under the phone's Save window (a turn), and the choice must not be lost
	private static Backup.Sel exportSel = Backup.Sel.all();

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
				boolean pOnly = Backup.parcelsOnly(sel);
				Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(pOnly ? ParcelCopy.MIME : "application/json")
						.putExtra(Intent.EXTRA_TITLE, pOnly ? ParcelCopy.exportName(System.currentTimeMillis()) : Backup.fileName());
				try {
					a.startActivityForResult(i, reqSave);
				} catch (Exception e) {
					Log.e(a, "EXPORT", "salvare", e);
				}
			}
		});
	}

	/** The file through the phone's share menu: WhatsApp, e-mail, Google Drive, Bluetooth… */
	private boolean shareData() {
		return shareData(null);
	}

	/** PKG not null: only that app (Google Drive); when it is not there, the Send menu as for everybody. */
	private boolean shareData(String pkg) {
		java.io.File f = Backup.exportFile(a, exportSel);
		if (f == null) { toast(Tr.t("Could not save", "Nu s-a putut salva")); return false; }
		Log.i(a, "EXPORT", "trimis " + f.getName() + " " + f.length() + " B");
		android.net.Uri u = ApkProvider.dataUri(f.getName());
		Intent send = new Intent(Intent.ACTION_SEND).setType(f.getName().endsWith(ParcelCopy.EXT) ? ParcelCopy.MIME : "application/json")
				.putExtra(Intent.EXTRA_STREAM, u)
				// v3.030.02: Drive names the file after the subject: the file's own name
				.putExtra(Intent.EXTRA_SUBJECT, f.getName())
				.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
		send.setClipData(android.content.ClipData.newRawUri(f.getName(), u));
		try {
			if (pkg != null) {
				try {
					a.startActivity(new Intent(send).setPackage(pkg));
					return true;
				} catch (android.content.ActivityNotFoundException none) {
					Log.i(a, "EXPORT", "Google Drive nu e pe telefon: meniul Trimite");
					toast(Tr.t("Google Drive is not on this phone: choose where to send it", "Google Drive nu e pe telefon: alege unde trimiți"));
				}
			}
			a.startActivity(Intent.createChooser(send, Tr.t("Share", "Trimite")));
			return true;
		} catch (Exception e) {
			Log.e(a, "EXPORT", "trimitere", e);
			return false;
		}
	}

	/** The copy was handed to the share menu. The app does not learn whether it was then saved. */
	private void copySent() {
		ParcelCopy.sent(a, exportSel);
		refreshWindow();
	}

	/** The name the file was saved with (the farmer may change it in the "Save" window). */
	private String savedName(android.net.Uri where) {
		try {
			android.database.Cursor c = a.getContentResolver().query(where, new String[] { android.provider.OpenableColumns.DISPLAY_NAME }, null, null, null);
			if (c != null) try {
				if (c.moveToFirst()) return c.getString(0);
			} finally {
				c.close();
			}
		} catch (Exception e) {
			Log.i(a, "EXPORT", "numele fișierului salvat nu se știe");
		}
		return Backup.fileName();
	}

	private void saveData(android.net.Uri where) {
		try {
			String text = Backup.export(a, exportSel);
			java.io.OutputStream out = a.getContentResolver().openOutputStream(where);
			out.write(text.getBytes("UTF-8"));
			out.close();
			Log.i(a, "EXPORT", "salvat pe telefon");
			ParcelCopy.sent(a, exportSel);
			if (copying) {
				copying = false;
				try {
					a.getContentResolver().takePersistableUriPermission(where, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
				} catch (Exception none) {
					Log.i(a, "EXPORT", "adresa copiei nu se poate păstra: " + none);
				}
				int n = 0;
				for (Parcels.Parcel q : Parcels.real(a)) if (!exportSel.offParcels.contains(q.id)) n++;
				ParcelCopy.remember(a, where, savedName(where), n);
				toast(Tr.t("The copy is saved", "Copia e salvată"), 2500);
				refreshWindow();
				if (!ParcelCopy.treeKept(a)) pickFolder(false); // v3.030.05: once; refusing it does not stop the saving
			} else toast(Tr.t("Saved: ", "Salvată: ") + savedName(where), 2500);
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
		BackupPanel win = backupPanel();
		// v3.030.02: the import window fills the screen, except in Farmer 3.0
		win.full = !(a instanceof FarmActivity && ((FarmActivity) a).onFarm3());
		win.imports(o, when + " · " + o.optString("device") + " · " + o.optString("version").replace("Meteo Alarm Android ", ""), new BackupPanel.Done() {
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
