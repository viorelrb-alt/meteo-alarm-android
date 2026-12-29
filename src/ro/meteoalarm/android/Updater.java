package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

import ro.meteoalarm.android.core.Tr;
import ro.meteoalarm.android.core.News;
import ro.meteoalarm.android.core.Release;

/**
 * Updates, only from ⚙︎ › Check for updates (v5.31: no automatic checks): the newest GitHub Release
 * is compared with the installed version and shown in the bottom window; "Descarcă" opens the APK
 * in the browser (the app installs nothing itself, no REQUEST_INSTALL_PACKAGES).
 */
final class Updater {
	private final Activity a;
	private final BottomSheet sheet;
	private final Handler handler = new Handler();
	private boolean busy;

	/** v5.24: checking now (the app does not close itself with the screen off then). */
	boolean working() {
		return busy;
	}
	boolean en;

	/** Why Play Protect may warn when the app (or one of its updates) is installed. */
	static String protectNote(boolean en) {
		return Tr.t(PROTECT_EN, PROTECT_RO);
	}

	/** v5.31 (Viorel 2026-11-14): the app no longer installs anything; the browser downloads the new version. */
	static final String PROTECT_EN = "About the Play Protect warning: Google may say the app \"may be harmful\" because it does not come from Google Play and its developer is not registered with Google. The app only tells you about a new version and never installs anything by itself. When the Play Protect window appears, tap \"More details\" (if shown), then \"Install without scanning\" (or \"Install anyway\").",
			PROTECT_RO = "Despre avertizarea Play Protect: Google poate spune că aplicația „poate fi dăunătoare” pentru că nu vine din Google Play și dezvoltatorul nu e înregistrat la Google. Aplicația doar te anunță de o versiune nouă și nu instalează nimic singură. Când apare fereastra Play Protect, apasă „Mai multe” (dacă apare), apoi „Instalează fără verificare” (sau „Instalează oricum”).";

	/**
	 * Samsung's Auto Blocker stops apps from outside Galaxy Store / Google Play from installing
	 * (Viorel 2026-11-04, v2.22): it must be off before installing or updating.
	 */
	static String autoBlocker() {
		return Tr.t("Samsung phones with Auto Blocker: turn it off before installing or updating the app (Settings › Security and privacy › Auto Blocker), otherwise the phone refuses to install; you can turn it back on afterwards.",
				"Telefoane Samsung cu Auto Blocker (Blocare automată): dezactivează-l înainte de instalarea sau actualizarea aplicației (Setări › Securitate și confidențialitate › Auto Blocker), altfel telefonul refuză instalarea; după aceea îl poți reactiva.");
	}

	Updater(Activity a, BottomSheet sheet) {
		this.a = a;
		this.sheet = sheet;
	}

	/** v1.520: the app's build number (versionCode). */
	int installedCode() {
		try {
			return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionCode;
		} catch (Exception e) {
			return -1;
		}
	}

	String installed() {
		try {
			return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
		} catch (Exception e) {
			return "0";
		}
	}

	private String close() {
		return Tr.t("Cancel", "Renunță");
	}

	private android.content.SharedPreferences prefs() {
		return a.getSharedPreferences("settings", Activity.MODE_PRIVATE);
	}

	/**
	 * The user agreed to updates from GitHub, in ⚙︎ › Check for updates. "ghConsent2" (v1.93): the
	 * consents given in v1.92, where the question came up by itself, do not count.
	 */
	boolean agreed() {
		return prefs().getBoolean("ghConsent2", false);
	}

	/** The line at the top of What's new, About and Help (Viorel 2026-11-02). */
	static String howTo(boolean en) {
		return Tr.t("To get updates: open ⚙︎ › Check for updates and, when asked, give your consent.", "Pentru actualizări: intră în ⚙︎ › Verifică actualizări și, când ești întrebat, dă-ți acordul.");
	}

	/**
	 * Viorel 2026-11-02: before any update, a notice that the updates come from GitHub (not from
	 * Google Play) and the user's consent, only from ⚙︎ › Check for updates: once when given, every
	 * time while refused. Without it nothing is checked or downloaded. THEN runs after "I agree".
	 */
	private void askConsent(final Runnable then) {
		String msg = Tr.t("Meteo Alarm does not come from Google Play. Its new versions are published on GitHub (github.com/viorelrb-alt/meteo-alarm-android). The app looks for a new version only when you choose Check for updates; it shows what is new and, when you tap Download, opens the download in the browser. You install it yourself from the downloaded file.\n\nDo you allow the app to check GitHub for updates? Without your consent it checks nothing; you can agree later from ⚙︎ › Check for updates.",
				"Meteo Alarm nu vine din Google Play. Versiunile noi sunt publicate pe GitHub (github.com/viorelrb-alt/meteo-alarm-android). Aplicația caută o versiune nouă doar când alegi Verifică actualizări; arată ce e nou și, când apeși Descarcă, deschide descărcarea în browser. O instalezi tu din fișierul descărcat.\n\nEști de acord ca aplicația să verifice actualizările pe GitHub? Fără acordul tău nu verifică nimic; îți poți da acordul mai târziu din ⚙︎ › Verifică actualizări.");
		Log.i(a, "UPDATE", "informare actualizare din GitHub afișată");
		sheet.show(Tr.t("Updates from GitHub", "Actualizări din GitHub"), msg, Tr.t("I agree", "Sunt de acord"), new Runnable() {
			public void run() {
				prefs().edit().putBoolean("ghConsent2", true).apply();
				Log.i(a, "UPDATE", "utilizatorul a acceptat actualizarea din GitHub");
				then.run();
			}
		}, Tr.t("Not now", "Nu acum"), new Runnable() {
			public void run() {
				Log.i(a, "UPDATE", "utilizatorul a refuzat actualizarea din GitHub");
				sheet.show(Tr.t("Updates from GitHub", "Actualizări din GitHub"), Tr.t("Without your consent the app will not update. You can change your mind any time from ⚙︎ › Check for updates.", "Fără acordul tău, aplicația nu se va actualiza. Te poți răzgândi oricând din ⚙︎ › Verifică actualizări."),
						null, null, Tr.t("Close", "Închide"));
			}
		});
	}

	/** MANUAL (from the menu): the window opens at once and also says when there is nothing new. */
	void check(final boolean manual) {
		if (busy) {
			// v3.02: a second tap while looking shows the window again (it did nothing).
			if (manual && checkMsg != null) {
				sheet.show(Tr.t("Updates", "Actualizări"), checkMsg, null, null, close());
				dots(checkMsg);
			}
			return;
		}
		if (!agreed()) {
			if (!manual) {
				Log.i(a, "UPDATE", "fără acord pentru actualizarea din GitHub, nu verific");
				return;
			}
			askConsent(new Runnable() {
				public void run() {
					check(true);
				}
			});
			return;
		}
		// v3.00 (Viorel): first, is there a connection at all?
		if (NetJob.kind(a) == 0) {
			Log.i(a, "UPDATE", "fără conexiune la internet, nu verific");
			if (manual) sheet.show(Tr.t("Updates", "Actualizări"), noNet(), null, null, Tr.t("Close", "Închide"));
			return;
		}
		busy = true;
		checkMsg = Tr.t("Checking GitHub for a new version…", "Caut pe GitHub o versiune nouă…");
		if (manual) {
			sheet.show(Tr.t("Updates", "Actualizări"), checkMsg, null, null, close());
			dots(checkMsg);
		}
		new Thread(new Runnable() {
			public void run() {
				Release r = null;
				String err = null;
				Exception ex = null;
				// v3.03 (Viorel 2026-11-08): one try on each: GitHub, the second GitHub server, Google Drive.
				for (int k = 0; k < 3 && r == null; k++) {
					if (k > 0) {
						if (NetJob.kind(a) == 0) break;
						final String m = k == 1 ? Tr.t("GitHub did not answer, trying the second server…", "GitHub nu a răspuns, încerc serverul secundar…")
								: Tr.t("GitHub did not answer, looking on Google Drive…", "GitHub nu a răspuns, caut pe Google Drive…");
						checkMsg = m;
						if (manual) handler.post(new Runnable() {
							public void run() {
								if (busy) dots(m);
							}
						});
					}
					try {
						r = source(a, k);
						err = null;
						ex = null;
						Log.i(a, "UPDATE", SRC[k] + ": v" + r.version + (r.size > 0 ? ", " + r.size + " octeți" : ""));
					} catch (Exception e) {
						ex = e;
						err = String.valueOf(e.getMessage());
						Log.i(a, "UPDATE", "verificarea pe " + SRC[k] + ": " + err + " (" + Fetcher.reason(e, false) + ")");
					}
				}
				final Release rr = r;
				final String ee = err;
				final Exception fx = ex;
				handler.post(new Runnable() {
					public void run() {
						busy = false;
						checkMsg = null;
						checked(rr, ee, fx, manual);
					}
				});
			}
		}).start();
	}

	/**
	 * v2.110 (Viorel): with ⚙︎ › Notifications on, once in 7 days the app asks GitHub for the newest
	 * version and, when there is a newer one, puts a notice in Android's notifications; a tap on it
	 * opens ⚙︎ › Check for updates. Each version is announced once. Runs in the background.
	 */
	static void weekly(Context ctx) {
		SharedPreferences p = Fetcher.prefs(ctx);
		// v2.152 (Viorel): also without notifications when the GitHub check was agreed (for the box in ⚙︎).
		boolean notify = Notifier.on(ctx);
		if (!notify && !p.getBoolean("ghConsent2", false)) return;
		long now = System.currentTimeMillis();
		String cur;
		int code;
		try {
			android.content.pm.PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
			cur = pi.versionName;
			@SuppressWarnings("deprecation")
			int c = pi.versionCode;
			code = c;
		} catch (Exception e) {
			return;
		}
		// v2.152 (Viorel): every day for the 2 weeks after an install, then once in 7 days.
		if (!cur.equals(p.getString("updDailyVer", ""))) p.edit().putString("updDailyVer", cur).putLong("updDailyFrom", now).apply();
		boolean daily = now - p.getLong("updDailyFrom", now) < 14 * 86400000L;
		if (now - p.getLong("updWeek", 0) < (daily ? 86400000L - 600000L : 7 * 86400000L)) return;
		if (!NetJob.online(ctx)) return;
		p.edit().putLong("updWeek", now).apply();
		try {
			Release r = source(ctx, 0);
			if (!r.newerThan(cur, code)) {
				Log.i(ctx, "UPDATE", "verificare " + (daily ? "zilnică" : "săptămânală") + ": nicio versiune nouă (pe GitHub " + Release.display(r.version) + ")");
				return;
			}
			remember(ctx, r, cur);
			if (!notify || r.version.equals(p.getString("updNotified", "")) || r.version.equals(p.getString("updSkip", ""))) return;
			p.edit().putString("updNotified", r.version).apply();
			Log.i(ctx, "UPDATE", "verificare săptămânală: versiune nouă " + Release.display(r.version) + ", notificare");
			Notifier.update(ctx, Tr.t("New version: ", "Versiune nouă: ") + Release.display(r.version),
					Tr.t("Tap to see what is new and download it.", "Atinge ca să vezi ce e nou și s-o descarci."));
		} catch (Exception e) {
			Log.e(ctx, "UPDATE", "verificarea săptămânală a eșuat: " + e.getMessage());
		}
	}

	/** v2.152: a newer version found (kept for the box at the top of ⚙︎ until the app is updated). */
	static void remember(Context ctx, Release r, String cur) {
		Fetcher.prefs(ctx).edit().putString("updAvail", r.version).putString("updUrl", r.apkUrl).putString("updPage", r.page).putString("updFor", cur).apply();
	}

	/** The newer version found for the installed one, or null (none, or the app was updated since). */
	String pending() {
		SharedPreferences p = prefs();
		String v = p.getString("updAvail", "");
		return v.length() > 0 && installed().equals(p.getString("updFor", "")) && !v.equals(p.getString("updSkip", "")) ? v : null;
	}

	/** v2.152 (Viorel): the box in ⚙︎: the download starts at once. */
	void downloadPending() {
		SharedPreferences p = prefs();
		Release r = new Release();
		r.version = p.getString("updAvail", "");
		r.apkUrl = p.getString("updUrl", "");
		r.page = p.getString("updPage", "");
		// v2.232: downloaded already and not installed: the window that says so (Auto Blocker on Samsung).
		if (r.version.equals(notInstalled())) {
			prefs().edit().putBoolean("updTriedSaid", false).apply();
			if (afterDownload()) return;
		}
		Log.i(a, "UPDATE", "caseta din ⚙︎: descarc v" + r.version);
		download(r);
	}

	/** The names of the sources, for the log. */
	private static final String[] SRC = { "GitHub", "serverul secundar GitHub", "Google Drive" };

	/** The newest version as source K tells it (0 GitHub Releases, 1 second GitHub server, 2 Google Drive). */
	private static Release source(Context c, int k) throws Exception {
		Release r;
		if (k == 0) {
			r = Release.parse(get(Release.LATEST));
			r.src = 0;
		} else r = Release.fromText(get(k == 1 ? Release.RAW_LATEST : Release.DRIVE_DOC), k);
		// v2.260 (Viorel 30.11): with the option on, the variant that may install from the app.
		if (direct(c)) r.useDirect();
		return r;
	}

	/** The text of the window while looking (null when not looking). */
	private String checkMsg;
	private String dotsHead, dotsTail;
	private int dotsN;

	/** v3.02 (Viorel): the "…" of MSG grows dot by dot while the window waits. */
	private void dots(String msg) {
		int i = msg.indexOf('…');
		boolean running = dotsHead != null;
		dotsHead = i < 0 ? msg : msg.substring(0, i);
		dotsTail = i < 0 ? "" : msg.substring(i + 1);
		if (!running) {
			dotsN = 0;
			handler.post(dotsTick);
		}
	}

	private void stopDots() {
		dotsHead = null;
		handler.removeCallbacks(dotsTick);
	}

	private final Runnable dotsTick = new Runnable() {
		public void run() {
			if (dotsHead == null) return;
			if (!sheet.isOpen()) {
				dotsHead = null;
				return;
			}
			dotsN = (dotsN + 1) % 4;
			sheet.setMessage(dotsHead + "...".substring(0, dotsN) + dotsTail);
			handler.postDelayed(this, 400);
		}
	};

	/** A short GET (8 s to connect, 12 s to answer); "HTTP code" on a bad answer. */
	private static String get(String url) throws Exception {
		HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
		c.setConnectTimeout(8000);
		c.setReadTimeout(12000);
		c.setRequestProperty("User-Agent", "MeteoAlarmAndroid");
		c.setRequestProperty("Accept", "application/vnd.github+json");
		try {
			int code = c.getResponseCode();
			if (code / 100 != 2) throw new Exception("HTTP " + code);
			InputStream in = c.getInputStream();
			java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
			byte[] buf = new byte[16384];
			int n;
			while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
			in.close();
			return out.toString("UTF-8");
		} finally {
			c.disconnect();
		}
	}

	private void checked(final Release r, String err, Exception ex, boolean manual) {
		stopDots();
		String cur = installed();
		String t = Tr.t("Updates", "Actualizări");
		if (r == null) Log.e(a, "UPDATE", "verificarea actualizărilor a eșuat: " + err);
		else Log.i(a, "UPDATE", "pe GitHub: v" + r.version + ", instalată v" + cur + (manual ? " (cerut)" : ""));
		if (r == null) {
			if (!manual) return;
			if (err != null && err.contains("404")) sheet.show(t, Tr.t("No version published yet.", "Încă nu e publicată nicio versiune."), null, null, Tr.t("Close", "Închide"));
			else {
				// v3.02 (Viorel): always the reason, and a button to try again.
				String m = NetJob.kind(a) == 0 ? noNet() : Tr.t("None of the update servers answered (GitHub, the second server, Google Drive). Try again in a few minutes.", "Niciun server de actualizare nu a răspuns (GitHub, serverul secundar, Google Drive). Încearcă din nou peste câteva minute.");
				Log.i(a, "UPDATE", "afișat: " + m);
				sheet.show(t, m, Tr.t("Try again", "Încearcă din nou"), new Runnable() {
					public void run() {
						check(true);
					}
				}, Tr.t("Close", "Închide"));
			}
			return;
		}
		if (!r.newerThan(cur, installedCode())) {
			if (manual) sheet.show(t, (Tr.t("You have the latest version, v", "Ai ultima versiune, v")) + cur + ".", null, null, Tr.t("Close", "Închide"));
			return;
		}
		// v2.240 (inventar §7): a skipped version is said only when asked for.
		if (!manual && r.version.equals(prefs().getString("updSkip", ""))) return;
		remember(a, r, cur);
		final String head = (Tr.t("Installed: v", "Instalată: v")) + cur + "    " + (Tr.t("New: v", "Nouă: v")) + r.version;
		final String tail = "\n\n" + protectNote(en) + "\n\n" + autoBlocker();
		// v3.029: the short text first; "Detalii" adds the full list under it.
		final News.Notes news = News.fromNotes(r.notes, Tr.name(Tr.lang()), cur);
		String what = news == null ? Release.summary(r.notes, "ro".equals(Tr.lang())) : shortNews(news);
		final String brief = what.length() > 0 ? head + "\n\n" + what : head;
		String msg = brief + tail;
		sheet.show(Tr.t("New version: v", "Versiune nouă: v") + r.version, msg, Tr.t("Download", "Descarcă"), new Runnable() {
			public void run() {
				download(r);
			}
		}, close());
		if (news != null && !news.all.isEmpty()) moreButton(brief, news, tail, false);
		// v2.232: this version was downloaded already and is still not installed: say so (as KoLib 3.6).
		if (r.version.equals(notInstalled())) {
			notInstalledNote();
			return;
		}
		// v2.240 (Viorel 2026-11-30, inventar §13): Security only on Samsung (Auto Blocker's page),
		// as Help says; elsewhere "Skip this version" (inventar §7).
		if (autoBlockerPhone()) sheet.setLeft(Tr.t("Security", "Securitate"), new Runnable() {
			public void run() {
				openAutoBlocker(a);
			}
		});
		else sheet.setLeft(Tr.t("Skip this version", "Sari peste versiune"), new Runnable() {
			public void run() {
				skip(r.version);
			}
		});
	}

	/** v3.029: "New features" (at most three) and "Improvements" (the generic lines, each once). */
	static String shortNews(News.Notes n) {
		StringBuilder b = new StringBuilder();
		if (!n.features.isEmpty()) {
			b.append(Tr.t("New features", "Funcții noi")).append(':');
			for (String f : n.features) b.append("\n• ").append(f);
		}
		if (!n.improvements.isEmpty()) {
			if (b.length() > 0) b.append("\n\n");
			b.append(Tr.t("Improvements", "Îmbunătățiri")).append(':');
			for (String k : n.improvements) b.append("\n• ").append("ui".equals(k) ? Tr.t("Interface improvements", "Îmbunătățiri ale interfeței")
					: "data".equals(k) ? Tr.t("Faster data updates", "Actualizare mai rapidă a datelor")
					: Tr.t("Fixes and more stable running", "Corecturi și funcționare mai stabilă"));
		}
		return b.toString();
	}

	private void moreButton(final String brief, final News.Notes n, final String tail, final boolean open) {
		sheet.details(open, new Runnable() {
			public void run() {
				StringBuilder all = new StringBuilder(brief);
				if (!open) {
					all.append("\n\n").append(Tr.t("All the news", "Toate noutățile")).append(':');
					for (String l : n.all) all.append("\n• ").append(l);
				}
				sheet.setMessage(all.append(tail).toString());
				moreButton(brief, n, tail, !open);
			}
		});
	}

	private static String noNet() {
		return Tr.t("No internet connection. Turn on Wi-Fi or mobile data and try again.", "Nu ai conexiune la internet. Pornește Wi-Fi-ul sau datele mobile și încearcă din nou.");
	}

	/** v2.240 (inventar §7): version V is not announced again (the ⚙︎ box and the notification); Check for updates still shows it. */
	private void skip(String v) {
		prefs().edit().putString("updSkip", v).apply();
		Log.i(a, "UPDATE", "utilizatorul sare peste v" + v);
		sheet.show(Tr.t("Updates", "Actualizări"), Tr.t("Version v", "Versiunea v") + v + Tr.t(" will not be announced again. Check for updates still shows it.", " nu mai e anunțată. Verifică actualizări o arată în continuare."), null, null, Tr.t("Close", "Închide"));
	}

	/**
	 * v2.240 (Viorel 2026-11-30, inventar §7 varianta A): the phone's download manager brings the
	 * APK into Downloads (its notification shows the progress); then the app checks it (the same
	 * package, a newer versionCode, the same signature) and opens Downloads, where the user taps it.
	 * The app still installs nothing itself (no REQUEST_INSTALL_PACKAGES). Without the download
	 * manager, or without a direct APK link, the browser does it as before.
	 */
	private long dlId = -1;
	private Release dlRel;

	void download(Release r) {
		android.app.DownloadManager dm = (android.app.DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);
		// v2.283 (Viorel 01.12): the phone's default browser downloads it; at the end its "Open" brings the
		// install window (the browser may install, Meteo Alarm may not). The .direct version keeps the
		// download manager and starts the install itself.
		if (!canDirect(a)) {
			Log.i(a, "UPDATE", "descărcare prin browserul implicit");
			browse(r);
			return;
		}
		if (dm == null || r.apkUrl.length() == 0 || !r.apkUrl.startsWith("https://")) {
			Log.i(a, "UPDATE", "fără manager de descărcări sau link direct: browserul");
			browse(r);
			return;
		}
		try {
			String name = "MeteoAlarmAndroid-v" + r.version + ".apk";
			android.app.DownloadManager.Request q = new android.app.DownloadManager.Request(android.net.Uri.parse(r.apkUrl));
			q.setTitle("Meteo Alarm v" + r.version);
			q.setMimeType("application/vnd.android.package-archive");
			q.setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
			// Android 10+: the public Downloads without any permission; before, the app's own folder.
			if (android.os.Build.VERSION.SDK_INT >= 29) q.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, name);
			else q.setDestinationInExternalFilesDir(a, android.os.Environment.DIRECTORY_DOWNLOADS, name);
			dlId = dm.enqueue(q);
			dlRel = r;
			prefs().edit().putLong("updDlId", dlId).putString("updDlVer", r.version).apply();
			Log.i(a, "UPDATE", "descărcarea v" + r.version + " pornită cu managerul de descărcări (id " + dlId + "): " + r.apkUrl);
			sheet.show("v" + r.version, Tr.t("Downloading…", "Se descarcă…"), null, null, Tr.t("Close", "Închide"));
			handler.removeCallbacks(dlTick);
			handler.postDelayed(dlTick, 700);
		} catch (Exception e) {
			Log.e(a, "UPDATE", "managerul de descărcări a refuzat (" + e + "): browserul");
			browse(r);
		}
	}

	/** v2.240: back in the app (it may have been closed): a download still known goes on being watched. */
	void resumeDownload() {
		if (dlId >= 0) return;
		SharedPreferences p = prefs();
		long id = p.getLong("updDlId", -1);
		String v = p.getString("updDlVer", "");
		if (id < 0 || v.length() == 0) return;
		p.edit().remove("updDlId").remove("updDlVer").apply();
		if (!installed().equals(v) && pendingRel(v) != null) {
			dlId = id;
			dlRel = pendingRel(v);
			handler.post(dlTick);
		}
	}

	private Release pendingRel(String v) {
		SharedPreferences p = prefs();
		if (!v.equals(p.getString("updAvail", ""))) return null;
		Release r = new Release();
		r.version = v;
		r.apkUrl = p.getString("updUrl", "");
		r.page = p.getString("updPage", "");
		return r;
	}

	/** v2.240: the download's progress in the window, then the check. */
	private final Runnable dlTick = new Runnable() {
		public void run() {
			if (dlId < 0 || dlRel == null) return;
			android.app.DownloadManager dm = (android.app.DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);
			android.database.Cursor c = null;
			try {
				c = dm.query(new android.app.DownloadManager.Query().setFilterById(dlId));
				if (c == null || !c.moveToFirst()) {
					Log.i(a, "UPDATE", "descărcarea a fost anulată");
					dlId = -1;
					return;
				}
				int st = c.getInt(c.getColumnIndex(android.app.DownloadManager.COLUMN_STATUS));
				long got = c.getLong(c.getColumnIndex(android.app.DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)), all = c.getLong(c.getColumnIndex(android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
				if (st == android.app.DownloadManager.STATUS_SUCCESSFUL || st == android.app.DownloadManager.STATUS_FAILED) prefs().edit().remove("updDlId").remove("updDlVer").apply();
				if (st == android.app.DownloadManager.STATUS_SUCCESSFUL) {
					dlId = -1;
					verify(dm, c.getLong(c.getColumnIndex(android.app.DownloadManager.COLUMN_ID)), dlRel);
					return;
				}
				if (st == android.app.DownloadManager.STATUS_FAILED) {
					int why = c.getInt(c.getColumnIndex(android.app.DownloadManager.COLUMN_REASON));
					dlId = -1;
					Log.e(a, "UPDATE", "descărcarea a eșuat (motiv " + why + ")");
					final Release r = dlRel;
					sheet.show("v" + r.version, Tr.t("The download failed. Try again, or download it in the browser.", "Descărcarea a eșuat. Încearcă din nou sau descarc-o în browser."), Tr.t("Try again", "Încearcă din nou"), new Runnable() {
						public void run() {
							download(r);
						}
					}, Tr.t("Close", "Închide"));
					sheet.setLeft(Tr.t("Browser", "Browser"), new Runnable() {
						public void run() {
							browse(r);
						}
					});
					return;
				}
				if (sheet.isOpen()) {
					String m = Tr.t("Downloading…", "Se descarcă…") + (all > 0 ? " " + Math.round(got * 100.0 / all) + " %" + "  (" + String.format(java.util.Locale.US, "%.1f / %.1f MB", got / 1048576.0, all / 1048576.0) + ")" : "");
					sheet.setMessage(m);
				}
			} catch (Exception e) {
				Log.e(a, "UPDATE", "starea descărcării: " + e);
			} finally {
				if (c != null) c.close();
			}
			handler.postDelayed(this, 700);
		}
	};

	/** v2.240: the downloaded APK must be this app, newer and signed with the same key; then Downloads opens. */
	private void verify(android.app.DownloadManager dm, long id, final Release r) {
		String bad = null;
		File tmp = new File(a.getCacheDir(), "update-check.apk");
		try {
			InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(dm.openDownloadedFile(id));
			FileOutputStream out = new FileOutputStream(tmp);
			byte[] buf = new byte[65536];
			int n;
			while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
			out.close();
			in.close();
			android.content.pm.PackageManager pm = a.getPackageManager();
			@SuppressWarnings("deprecation")
			android.content.pm.PackageInfo got = pm.getPackageArchiveInfo(tmp.getPath(), android.content.pm.PackageManager.GET_SIGNATURES);
			@SuppressWarnings("deprecation")
			android.content.pm.PackageInfo mine = pm.getPackageInfo(a.getPackageName(), android.content.pm.PackageManager.GET_SIGNATURES);
			if (got == null) bad = "fișierul nu e un APK valid";
			else if (!a.getPackageName().equals(got.packageName)) bad = "alt pachet (" + got.packageName + ")";
			else if (got.versionCode <= installedCode()) bad = "versionCode " + got.versionCode + " nu e mai nou decât " + installedCode();
			else if (got.signatures == null || mine.signatures == null || got.signatures.length == 0 || !got.signatures[0].equals(mine.signatures[0])) bad = "semnătura diferă de cea a aplicației instalate";
			// v2.250 (Viorel 30.11): kept for the install from the app (option in ⚙︎)
			if (bad == null && canDirect(a)) {
				File keep = ApkProvider.file(a);
				keep.delete();
				if (!tmp.renameTo(keep)) bad = "nu s-a putut păstra pentru instalare";
			}
		} catch (Exception e) {
			bad = "nu s-a putut citi (" + e.getClass().getSimpleName() + ")";
		} finally {
			tmp.delete();
		}
		if (bad != null) {
			Log.e(a, "UPDATE", "v" + r.version + " descărcată, dar respinsă: " + bad);
			dm.remove(id);
			sheet.show("v" + r.version, Tr.t("The downloaded file is not a valid update of this app, so it was deleted. Try again later.", "Fișierul descărcat nu e o actualizare validă a acestei aplicații, așa că a fost șters. Încearcă din nou mai târziu."), null, null, Tr.t("Close", "Închide"));
			return;
		}
		Log.i(a, "UPDATE", "v" + r.version + " descărcată și verificată (pachet, versionCode, semnătură)");
		tried(r);
		trashOld("MeteoAlarmAndroid-v" + r.version + ".apk");
		final boolean dir = canDirect(a);
		final String msg = Tr.t("Downloaded and checked: it is this app, newer and signed by the same author.", "Descărcată și verificată: e această aplicație, mai nouă și semnată de același autor.") + "\n\n"
				+ (dir ? Tr.t("Tap Install: the app starts the install; confirm it. The first time, the phone asks you to allow installs from Meteo Alarm.", "Apasă Instalează: aplicația pornește instalarea; confirm-o. Prima dată, telefonul îți cere să permiți instalarea din Meteo Alarm.")
						: myFiles(a) != null ? Tr.t("Tap Install: My Files opens; tap the Meteo Alarm file under Recent files (or Installation files) and confirm. The first time, the phone asks you to allow installs from My Files.",
								"Apasă Instalează: se deschide Fișierele mele; atinge fișierul Meteo Alarm din Fișiere recente (sau Fișiere de instalare) și confirmă. Prima dată, telefonul îți cere să permiți instalarea din Fișierele mele.")
						: Tr.t("Tap Install: Downloads opens; tap the file and confirm. The first time, the phone asks you to allow installs from that app.", "Apasă Instalează: se deschid Descărcările; atinge fișierul și confirmă. Prima dată, telefonul îți cere să permiți instalarea din acea aplicație."))
				+ (direct(a) && !declared(a) ? "\n\n" + Tr.t("This is the version that installs from the app: Play Protect reports it as harmful; tap Install anyway.", "Aceasta e versiunea care se instalează din aplicație: Play Protect o raportează ca dăunătoare; apasă Instalează oricum.") : "")
				+ (autoBlockerPhone() ? "\n\n" + autoBlocker() : "");
		sheet.show(Tr.t("New version: v", "Versiune nouă: v") + r.version, msg, Tr.t("Install", "Instalează"), new Runnable() {
			public void run() {
				if (dir) installDirect(r.version);
				else openDownloads();
			}
		}, Tr.t("Not now", "Nu acum"));
		if (autoBlockerPhone()) sheet.setLeft(Tr.t("Security", "Securitate"), new Runnable() {
			public void run() {
				openAutoBlocker(a);
			}
		});
	}

	/**
	 * v2.260 (Viorel 30.11): after a new version is downloaded and checked, the older APKs of the app
	 * in Downloads go to the bin (Android 11+: the phone asks once for all of them; before, they are
	 * deleted). KEEP is the new file's name.
	 */
	private void trashOld(String keep) {
		try {
			if (android.os.Build.VERSION.SDK_INT < 29) {
				File dir = a.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS);
				File[] fs = dir == null ? null : dir.listFiles();
				int n = 0;
				if (fs != null) for (File f : fs)
					if (f.getName().startsWith("MeteoAlarmAndroid-v") && f.getName().endsWith(".apk") && !f.getName().equals(keep) && f.delete()) n++;
				if (n > 0) Log.i(a, "UPDATE", n + " APK vechi șterse din Descărcări");
				return;
			}
			android.net.Uri col = android.net.Uri.parse("content://media/external/downloads");
			java.util.ArrayList<android.net.Uri> old = new java.util.ArrayList<android.net.Uri>();
			StringBuilder names = new StringBuilder();
			android.database.Cursor c = a.getContentResolver().query(col, new String[] { "_id", "_display_name" }, "_display_name LIKE ?", new String[] { "MeteoAlarmAndroid-v%.apk" }, null);
			if (c != null) {
				try {
					while (c.moveToNext()) {
						String name = c.getString(1);
						if (name == null || name.equals(keep)) continue;
						old.add(android.content.ContentUris.withAppendedId(col, c.getLong(0)));
						names.append(names.length() > 0 ? ", " : "").append(name);
					}
				} finally {
					c.close();
				}
			}
			if (old.isEmpty()) return;
			if (android.os.Build.VERSION.SDK_INT >= 30) {
				// The APKs this app downloaded are its own: they go to the bin without a question
				// (IS_TRASHED = 1); only the others (e.g. downloaded with the browser) need the phone's OK.
				java.util.ArrayList<android.net.Uri> ask = new java.util.ArrayList<android.net.Uri>();
				int n = 0;
				for (android.net.Uri u : old)
					try {
						android.content.ContentValues v = new android.content.ContentValues();
						v.put("is_trashed", 1);
						if (a.getContentResolver().update(u, v, null, null) > 0) n++;
						else ask.add(u);
					} catch (Exception e) {
						ask.add(u);
					}
				if (n > 0) Log.i(a, "UPDATE", n + " APK vechi mutate în coșul de gunoi: " + names);
				if (ask.isEmpty()) return;
				old = ask;
				android.app.PendingIntent pi = (android.app.PendingIntent) android.provider.MediaStore.class
						.getMethod("createTrashRequest", android.content.ContentResolver.class, java.util.Collection.class, boolean.class)
						.invoke(null, a.getContentResolver(), old, true);
				a.startIntentSenderForResult(pi.getIntentSender(), 4712, null, 0, 0, 0);
				Log.i(a, "UPDATE", "APK vechi spre coșul de gunoi (cu acordul tău): " + names);
			} else {
				int n = 0;
				for (android.net.Uri u : old)
					try {
						n += a.getContentResolver().delete(u, null, null);
					} catch (Exception e) {
						// not ours: left
					}
				if (n > 0) Log.i(a, "UPDATE", n + " APK vechi șterse din Descărcări: " + names);
			}
		} catch (Exception e) {
			Log.w(a, "UPDATE", "APK vechi: nu s-au putut muta în coș (" + e.getClass().getSimpleName() + ")");
		}
	}

	/** v2.250 (Viorel 30.11): the option ⚙︎ › Update from the app: the app starts the install itself. */
	static boolean direct(Context c) {
		return c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("updVariant", false);
	}

	/**
	 * v2.260 (Viorel 30.11): the usual APK has no permission to install apps (Play Protect reports
	 * an app with it as harmful); only the variant chosen with the option has it.
	 */
	static boolean declared(Context c) {
		try {
			String[] p = c.getPackageManager().getPackageInfo(c.getPackageName(), android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions;
			if (p != null) for (String x : p)
				if ("android.permission.REQUEST_INSTALL_PACKAGES".equals(x)) return true;
		} catch (Exception e) {
			// not found: as without
		}
		return false;
	}

	/** v2.260: the option is on and this APK may install: the install starts from the app. */
	static boolean canDirect(Context c) {
		return direct(c) && declared(c);
	}

	/** Android 8+: the user has allowed this app to install apps (by reflection: compiled against API 23). */
	private boolean mayInstall() {
		if (android.os.Build.VERSION.SDK_INT < 26) return true;
		try {
			return (Boolean) android.content.pm.PackageManager.class.getMethod("canRequestPackageInstalls").invoke(a.getPackageManager());
		} catch (Exception e) {
			return true;
		}
	}

	/** v2.250: the kept APK to the system installer; first, if needed, the page where installs from Meteo Alarm are allowed. */
	private void installDirect(final String v) {
		File f = ApkProvider.file(a);
		if (!f.exists() || f.length() == 0) {
			Log.e(a, "UPDATE", "instalare din aplicație: fișierul păstrat lipsește; Descărcările");
			openDownloads();
			return;
		}
		if (!mayInstall()) {
			Log.i(a, "UPDATE", "instalare din aplicație: trebuie permisă instalarea din Meteo Alarm");
			sheet.show("v" + v, Tr.t("Allow Meteo Alarm to install apps: turn on the switch on the next page, come back and tap Install.", "Permite aplicației Meteo Alarm să instaleze aplicații: pornește comutatorul pe pagina următoare, revino și apasă Instalează."),
					Tr.t("Open settings", "Deschide setările"), new Runnable() {
						public void run() {
							Intent i = new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", android.net.Uri.parse("package:" + a.getPackageName()));
							if (!open(a, i, "instalare din surse necunoscute")) open(a, new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS), "securitate");
						}
					}, Tr.t("Not now", "Nu acum"));
			sheet.setLeft(Tr.t("Install", "Instalează"), new Runnable() {
				public void run() {
					installDirect(v);
				}
			});
			return;
		}
		try {
			Intent i = new Intent(Intent.ACTION_VIEW);
			i.setDataAndType(ApkProvider.uri(), "application/vnd.android.package-archive");
			i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
			a.startActivity(i);
			sheet.hide();
			Log.i(a, "UPDATE", "instalare din aplicație: v" + v + " dată instalatorului sistemului");
		} catch (Exception e) {
			Log.e(a, "UPDATE", "instalatorul nu s-a deschis (" + e + "); Descărcările");
			openDownloads();
		}
	}

	/** v2.283: Samsung's My Files, by its launcher; null when the phone has none. */
	static Intent myFiles(Activity a) {
		if (!"samsung".equalsIgnoreCase(android.os.Build.MANUFACTURER)) return null;
		try {
			return a.getPackageManager().getLaunchIntentForPackage("com.sec.android.app.myfiles");
		} catch (Exception e) {
			return null;
		}
	}

	/** v2.240: the phone's Downloads (the user installs the file from there). */
	private void openDownloads() {
		// v2.283 (Viorel 01.12, A54): My Files opened by its own launcher (the LAUNCH_MY_FILES action showed
		// its About page); its home lists the new APK under Recent files and Installation files.
		Intent mf = myFiles(a);
		if (mf != null && open(a, mf, "Fișierele mele")) return;
		Intent i = new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS);
		if (!open(a, i, "Descărcări")) open(a, new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("content://com.android.externalstorage.documents/root/primary")), "fișiere");
	}

	/** An answer of a busy server (5xx, 429): worth trying again. */
	/**
	 * v5.31 (Viorel 2026-11-14, Play Protect): the app no longer downloads or installs the new
	 * version itself; the browser downloads it and the user installs it from the downloaded file.
	 */
	private void browse(Release r) {
		String t = "v" + r.version;
		String url = r.apkUrl.length() > 0 ? r.apkUrl : r.page.length() > 0 ? r.page : "https://github.com/" + Release.REPO + "/releases/latest";
		Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
		i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		// v2.283: straight to the default browser (not the GitHub app or a chooser).
		try {
			android.content.pm.ResolveInfo ri = a.getPackageManager().resolveActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com/")), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
			String pk = ri != null && ri.activityInfo != null ? ri.activityInfo.packageName : null;
			if (pk != null && !pk.equals("android") && !pk.contains("resolver")) {
				i.setPackage(pk);
				if (i.resolveActivity(a.getPackageManager()) == null) i.setPackage(null);
				else Log.i(a, "UPDATE", "browserul implicit: " + pk);
			}
		} catch (Exception e) {
			i.setPackage(null);
		}
		try {
			a.startActivity(i);
			tried(r);
			Log.i(a, "UPDATE", "descărcarea v" + r.version + " deschisă în browser: " + url);
			sheet.show(t, Tr.t("The download opens in the browser. When it is done, open the file from the notification or from Downloads and confirm the install. The first time, the phone asks you to allow installs from the browser.",
					"Descărcarea se deschide în browser. Când se termină, deschide fișierul din notificare sau din Descărcări și confirmă instalarea. Prima dată, telefonul îți cere să permiți instalarea din browser."), null, null, Tr.t("Close", "Închide"));
		} catch (Exception e) {
			Log.e(a, "UPDATE", "browserul nu a putut fi deschis: " + e);
			sheet.show(t, Tr.t("No browser could be opened. The new version is at github.com/viorelrb-alt/meteo-alarm-android/releases.",
					"Nu s-a putut deschide niciun browser. Versiunea nouă e la github.com/viorelrb-alt/meteo-alarm-android/releases."), null, null, Tr.t("Close", "Închide"));
		}
	}

	/** v2.232: the time the browser needs to download the new version before we ask about it. */
	private static final long TRY_MS = 45000;

	/** v2.232: the download of R was opened in the browser (from the version installed now). */
	private void tried(Release r) {
		prefs().edit().putString("updTried", r.version).putString("updTriedFrom", installed()).putLong("updTriedAt", System.currentTimeMillis())
				.putString("updTriedUrl", r.apkUrl).putString("updTriedPage", r.page).putBoolean("updTriedSaid", false).apply();
	}

	/**
	 * v2.232 (Viorel 2026-11-30, as KoLib 3.6): the version whose download was opened at least
	 * TRY_MS ago while this version is still installed (so it was not installed), or null.
	 */
	String notInstalled() {
		SharedPreferences p = prefs();
		String v = p.getString("updTried", "");
		if (v.length() == 0) return null;
		if (!installed().equals(p.getString("updTriedFrom", ""))) {
			// Installed since (or another version): forget it.
			p.edit().remove("updTried").remove("updTriedFrom").remove("updTriedAt").remove("updTriedSaid").apply();
			return null;
		}
		return System.currentTimeMillis() - p.getLong("updTriedAt", 0) >= TRY_MS ? v : null;
	}

	/**
	 * v2.232 (Viorel 2026-11-30, as KoLib 3.6): back in the app after the download was opened and
	 * the new version is still not installed: the window says so, once for that version, with the
	 * Auto Blocker box on Samsung phones. True when it was shown.
	 */
	boolean afterDownload() {
		final String v = notInstalled();
		if (v == null || prefs().getBoolean("updTriedSaid", false) || sheet.isOpen()) return false;
		prefs().edit().putBoolean("updTriedSaid", true).apply();
		final Release r = new Release();
		SharedPreferences p = prefs();
		r.version = v;
		r.apkUrl = p.getString("updTriedUrl", "");
		r.page = p.getString("updTriedPage", "");
		Log.i(a, "UPDATE", "v" + v + " descărcată, dar neinstalată" + (autoBlockerPhone() ? " (Samsung: poate Auto Blocker)" : ""));
		String msg = Tr.t("Installed: v", "Instalată: v") + installed() + "    " + Tr.t("New: v", "Nouă: v") + v + "\n\n"
				+ Tr.t("Open the downloaded file from the notification or from Downloads and confirm the install, or download it again.",
						"Deschide fișierul descărcat din notificare sau din Descărcări și confirmă instalarea, sau descarc-o din nou.")
				+ "\n\n" + protectNote(en);
		sheet.show(Tr.t("New version: v", "Versiune nouă: v") + v, msg, Tr.t("Download again", "Descarcă din nou"), new Runnable() {
			public void run() {
				download(r);
			}
		}, Tr.t("Not now", "Nu acum"));
		notInstalledNote();
		return true;
	}

	/** v2.232: "The update was not installed." and, on Samsung, the Auto Blocker box with Open Settings. */
	private void notInstalledNote() {
		String st = Tr.t("The update was not installed.", "Actualizarea nu a fost instalată.");
		if (!autoBlockerPhone()) {
			sheet.note(st, null, null, null, null);
			return;
		}
		sheet.note(st, Tr.t("Samsung's Auto Blocker may have stopped it.", "Poate că Auto Blocker de la Samsung a oprit-o."),
				Tr.t("Turn it off in Settings › Security and privacy › Auto Blocker, then try again. You can turn it back on afterwards.",
						"Dezactivează-l din Setări › Securitate și confidențialitate › Auto Blocker, apoi încearcă din nou. Îl poți reactiva după aceea."),
				Tr.t("Open Settings", "Deschide Setările"), new Runnable() {
					public void run() {
						Log.i(a, "UPDATE", "Auto Blocker: deschid setările");
						openAutoBlocker(a);
					}
				});
	}

	/** A Samsung phone with One UI 6 or newer (Android 14+), where Auto Blocker exists. */
	static boolean autoBlockerPhone() {
		return "samsung".equalsIgnoreCase(android.os.Build.MANUFACTURER) && android.os.Build.VERSION.SDK_INT >= 34;
	}

	/**
	 * v3.50 (Viorel): Auto Blocker's own page when the phone opens it, else Security and privacy, else
	 * the settings; on other phones Play Protect, else the security settings. Each try is logged.
	 */
	static void openAutoBlocker(Activity a) {
		java.util.List<Intent> tries = new java.util.ArrayList<Intent>();
		if ("samsung".equalsIgnoreCase(android.os.Build.MANUFACTURER)) {
			tries.add(new Intent("com.samsung.android.settings.AUTO_BLOCKER"));
			tries.add(new Intent("com.samsung.settings.AUTO_BLOCKER_SETTINGS"));
			tries.add(new Intent().setClassName("com.android.settings", "com.samsung.android.settings.privacy.AutoBlockerSettingsActivity"));
			tries.add(new Intent().setClassName("com.android.settings", "com.samsung.android.settings.autoblocker.AutoBlockerSettingsActivity"));
			tries.add(new Intent("com.samsung.android.settings.SECURITY_AND_PRIVACY"));
		} else {
			tries.add(new Intent().setClassName("com.google.android.gms", "com.google.android.gms.security.settings.VerifyAppsSettingsActivity"));
		}
		tries.add(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS));
		tries.add(new Intent(android.provider.Settings.ACTION_SETTINGS));
		for (Intent i : tries) if (open(a, i, String.valueOf(i.getComponent() != null ? i.getComponent().getClassName() : i.getAction()))) return;
	}

	private static boolean open(Activity a, Intent i, String what) {
		i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		try {
			if (i.resolveActivity(a.getPackageManager()) == null) {
				Log.i(a, "UPDATE", "setări: " + what + " nu există pe acest telefon");
				return false;
			}
			a.startActivity(i);
			Log.i(a, "UPDATE", "setări deschise: " + what);
			return true;
		} catch (Exception e) {
			Log.i(a, "UPDATE", "setări: " + what + " nu s-a putut deschide (" + e + ")");
			return false;
		}
	}
}
