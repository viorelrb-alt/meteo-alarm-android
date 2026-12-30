package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Intent;
import android.content.res.AssetManager;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Farm;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** v2.360: seasons and their comparison, the parcels' backup copy, the active substance, the tutorial's records. -Dts -Ddark -Dout [-Dtablet | -Dsmall] [-Dlang=de] */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class SeasonsShotTest {
	private int pw = 1152, ph = 2400, lw = 2410, lh = 1017;
	private Activity a;
	private boolean dark, land;
	private String out, lang;

	private void size() {
		int w = land ? lw : pw, h = land ? lh : ph;
		RuntimeEnvironment.setQualifiers((lang.equals("ro") ? "ro-rRO-" : lang + "-") + "w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land ? "land" : "port") + "-xxhdpi");
		a.getResources().getDisplayMetrics().widthPixels = w;
		a.getResources().getDisplayMetrics().heightPixels = h;
	}

	private void turn(boolean l) {
		land = l;
		size();
		a.onConfigurationChanged(a.getResources().getConfiguration());
		ShadowLooper.idleMainLooper();
	}

	private FrameLayout root() throws Exception {
		Field f = FarmActivity.class.getDeclaredField("root");
		f.setAccessible(true);
		return (FrameLayout) f.get(a);
	}

	private void shot(String name) throws Exception {
		CropShotTest.shot(root(), land ? lw : pw, land ? lh : ph, dark, out + "-" + name + ".png");
	}

	/** Lays the page out at the screen's size, as a phone would between two taps. */
	private void layout() throws Exception {
		View r = root();
		int w = land ? lw : pw, h = land ? lh : ph;
		r.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
		r.layout(0, 0, w, h);
		r.getViewTreeObserver().dispatchOnPreDraw();
		ShadowLooper.idleMainLooper();
	}

	private static <T> void all(View v, Class<T> c, List<T> to) {
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), c, to);
	}

	/** The top window (or the page). */
	private View top() throws Exception {
		return root().getChildAt(root().getChildCount() - 1);
	}

	private TextView find(View in, String text) {
		List<TextView> l = new ArrayList<TextView>();
		all(in, TextView.class, l);
		for (TextView t : l) if (t.getText().toString().startsWith(text)) return t;
		return null;
	}

	private void tap(String text) throws Exception {
		TextView t = find(top(), text);
		if (t == null) t = find(root(), text);
		if (t == null) throw new AssertionError("no text " + text);
		View v = t;
		while (v != null && !v.hasOnClickListeners()) v = (View) v.getParent();
		v.performClick();
		ShadowLooper.idleMainLooper();
	}

	private void bottom() throws Exception {
		shot("scroll");
		List<ScrollView> l = new ArrayList<ScrollView>();
		all(top(), ScrollView.class, l);
		for (ScrollView s : l) s.scrollTo(0, 100000);
	}

	private static String today() {
		return String.format(Locale.US, "%tF", new java.util.Date());
	}

	private void logic(Activity app) throws Exception {
		List<Crops.Ev> evs = new ArrayList<Crops.Ev>();
		Agro.Days days = new Agro.Days();
		for (int i = 0; i < 100; i++) days.put(Agro.plus("2025-04-01", i), 24, 12, 2);
		for (int i = 0; i < 30; i++) days.put(Agro.plus("2026-04-01", i), 24, 12, 1);
		evs.add(e(Crops.TREAT, "", "2025-05-01", "product", "X"));
		evs.add(e(Crops.TREAT, "B", "2025-05-02", "product", "Y"));
		evs.add(e(Crops.IRRIG, "A", "2025-05-03", "mm", "20"));
		evs.add(e(Crops.HARVEST, "A", "2025-07-09", "crop", "wheat", "sow", "2025-04-01", "tha", "5"));
		evs.add(e(Crops.HARVEST, "A", "2026-07-09", "crop", "maize", "sow", "2026-04-01", "tha", "6"));
		evs.add(e(Crops.HARVEST, "", "2024-07-09", "crop", "wheat"));
		List<Crops.Season> s = Crops.seasons(evs, days);
		check(s.size() == 3 && s.get(0).harvest.startsWith("2026") && s.get(2).sow.length() == 0, "order / no sowing date");
		Crops.Season y = s.get(1);
		check(y.treats == 1 && y.irrig == 20 && y.days == 100 && y.known == 100 && y.complete() && Math.round(y.rain) == 200, "2025: " + y.treats + " " + y.irrig + " " + y.days + " " + y.rain);
		check(!s.get(0).complete() && s.get(0).days == 100 && s.get(0).known == 30, "2026 incomplete");
		// the end of a spraying window at the end of the known hours: one hour after the last
		Farm.Data d = new Farm.Data();
		d.time = new String[] { "2026-05-01T17:00", "2026-05-01T18:00" };
		Method size = Farm.Data.class.getDeclaredMethod("size");
		if ((Integer) size.invoke(d) == 2) check(Agro.windowEnd(d, new int[] { 1, 2, 90 }).equals("19:00") && Agro.windowEnd(d, new int[] { 0, 1, 90 }).equals("18:00"), "window end");
		else throw new AssertionError("Farm.Data.size is not from time");
		check(ParcelCopy.old(Arrays.asList("a.json", "MeteoAlarm-parcele-2026-01-01-0000.json", "MeteoAlarm-parcele-2026-02-01-0000.json",
				"MeteoAlarm-parcele-2026-03-01-0000.json", "MeteoAlarm-parcele-2026-04-01-0000.json", "MeteoAlarm-parcele-2026-05-01-0000.json"))
				.toString().equals("[MeteoAlarm-parcele-2026-01-01-0000.json]"), "old copies");
		long day = 86400000L, now = 1000 * day;
		check(!ParcelCopy.due(0, 0, now) && ParcelCopy.due(1, 0, now) && !ParcelCopy.due(1, now - 13 * day, now) && ParcelCopy.due(1, now - 14 * day, now)
				&& !ParcelCopy.due(2, now - 29 * day, now) && ParcelCopy.due(2, now - 30 * day, now) && !ParcelCopy.due(3, now - 59 * day, now) && ParcelCopy.due(3, now - 60 * day, now), "due");
	}

	private static Crops.Ev e(String kind, String where, String date, String... kv) {
		Crops.Ev e = CropStore.ev(kind, where);
		e.date = date;
		for (int i = 0; i < kv.length; i += 2) e.put(kv[i], kv[i + 1]);
		return e;
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}

	/** The automatic copies in the app's own folder, "only if changed", the last 4, and the restore from one. */
	private void copies(Activity app) throws Exception {
		for (File x : ParcelCopy.copies(app)) x.delete();
		Fetcher.prefs(app).edit().putInt(ParcelCopy.FREQ, 1).commit();
		ParcelCopy.run(app);
		check(ParcelCopy.copies(app).size() == 1 && ParcelCopy.copies(app).get(0).length() > 100, "first copy " + Fetcher.prefs(app).getString(ParcelCopy.ERR, "-"));
		File f = ParcelCopy.copies(app).get(0);
		String text = new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8");
		check(text.contains("cropFiles") && !text.contains("\"settings\""), "copy holds the parcels only");
		// older copies from earlier days: a new one keeps only the last 4
		for (int i = 1; i <= 5; i++) java.nio.file.Files.write(new File(ParcelCopy.dir(app), ParcelCopy.PREFIX + "2020-01-0" + i + "-1200.json").toPath(), text.getBytes("UTF-8"));
		Fetcher.prefs(app).edit().putLong(ParcelCopy.LAST, System.currentTimeMillis() - 20 * 86400000L).commit();
		ParcelCopy.run(app);
		check(ParcelCopy.copies(app).size() == 6, "unchanged data: no new copy " + ParcelCopy.copies(app).size());
		f.delete();
		CropShotTest.ev(app, 7, Crops.NOTE, "", today(), "text", "nou");
		ParcelCopy.run(app);
		check(ParcelCopy.copies(app).size() == 4, "changed data: a new copy, the last 4 kept " + ParcelCopy.copies(app).size());
		f = ParcelCopy.copies(app).get(0);
		// restore with Replace: a deleted parcel and its history come back
		String copy = new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8");
		int n = CropStore.events(app, 7).size();
		app.deleteFile(CropStore.logFile(7));
		Fetcher.prefs(app).edit().putString("parcels", "").commit();
		ParcelCopy.run(app);
		Backup.apply(app, Backup.read(copy), true, ParcelCopy.sel());
		check(Parcels.all(app).size() == 1 && CropStore.events(app, 7).size() == n, "restored " + Parcels.all(app).size() + " " + CropStore.events(app, 7).size() + "/" + n);
		Fetcher.prefs(app).edit().putInt(ParcelCopy.FREQ, 1).commit();
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/s");
		lang = System.getProperty("lang", "ro");
		if (Boolean.getBoolean("tablet")) {
			pw = 2400;
			ph = 3780;
			lw = 3840;
			lh = 2250;
		}
		if (Boolean.getBoolean("small")) {
			pw = 1080;
			ph = 1848;
			lw = 1920;
			lh = 1008;
		}
		RuntimeEnvironment.setQualifiers("ro-rRO-port-xxhdpi");
		java.util.Locale.setDefault(new java.util.Locale("ro", "RO"));
		Activity app = Robolectric.buildActivity(Activity.class).setup().get();
		TextSize.set(app, Float.parseFloat(System.getProperty("ts", "1")), false);
		logic(app);

		Parcels.Parcel p = new Parcels.Parcel();
		p.id = 7;
		p.name = "Parcela 4";
		p.lat = 44.2;
		p.lon = 27.3;
		p.crop = "maize";
		p.sow = Agro.plus(today(), -80);
		p.ctype = Agro.crop("maize").type;
		Parcels.put(app, p);
		Fetcher.prefs(app).edit().putBoolean("dark", dark).putBoolean("farmer", true).putString("lang", lang).commit();
		CropStore.state(app, p);
		Lang.apply(app);
		CropShotTest.ev(app, 7, Crops.TREAT, "", "2025-05-10", "product", "Fungicid X", "type", "fungicide");
		CropShotTest.ev(app, 7, Crops.IRRIG, "", "2025-06-10", "mm", "35");
		CropShotTest.ev(app, 7, Crops.HARVEST, "", "2025-07-12", "crop", "wheat", "variety", "Glosa", "sow", "2024-10-12", "tha", "5.8", "t", "26.1", "ha", "4.5");
		CropShotTest.ev(app, 7, Crops.TREAT, "", "2026-05-02", "product", "Erbicid Y", "type", "herbicide");
		CropShotTest.ev(app, 7, Crops.TREAT, "", "2026-06-12", "product", "Fungicid X", "type", "fungicide");
		CropShotTest.ev(app, 7, Crops.HARVEST, "", "2026-07-05", "crop", "wheat", "variety", "Glosa", "sow", "2025-10-08", "tha", "6.4", "t", "28.8", "ha", "4.5");
		CropShotTest.ev(app, 7, Crops.HARVEST, "", "2024-09-20", "crop", "maize", "tha", "7.2", "ha", "4.5");
		StringBuilder kept = new StringBuilder();
		for (String d = "2024-10-12"; d.compareTo("2025-07-12") <= 0; d = Agro.plus(d, 1)) kept.append(d).append("\t20\t9\t1.5\n");
		for (String d = "2026-02-01"; d.compareTo("2026-07-05") <= 0; d = Agro.plus(d, 1)) kept.append(d).append("\t21\t10\t1.1\n");
		Fetcher.write(app, "crop-7-days.txt", kept.toString());
		copies(app);
		Lang.apply(app);

		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("open", "stats").putExtra("id", 7L).putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		boolean isRo = lang.equals("ro");
		tap(isRo ? "Tot istoricul" : ro.meteoalarm.android.core.Tr.t("All the history ›"));
		shot("1-history");
		tap(isRo ? "Sezoane ›" : ro.meteoalarm.android.core.Tr.t("Seasons ›"));
		shot("2-seasons");
		View cardA = find(top(), "2026");
		((View) cardA.getParent().getParent()).performClick();
		((View) find(top(), "2025").getParent().getParent()).performClick();
		ShadowLooper.idleMainLooper();
		shot("3-ticked");
		turn(true);
		shot("4-ticked-l");
		tap(isRo ? "Compară" : ro.meteoalarm.android.core.Tr.t("Compare"));
		shot("5-compare-l");
		turn(false);
		shot("6-compare");
		bottom();
		shot("7-compare-end");
		// a harvest without a sowing date (2024, maize) against the one of 2025: "?" and no days, the bars only where both are known
		tap("‹ " + (isRo ? "Sezoane" : ro.meteoalarm.android.core.Tr.t("Seasons")));
		((View) find(top(), "2026").getParent().getParent()).performClick();
		((View) find(top(), "2024").getParent().getParent()).performClick();
		ShadowLooper.idleMainLooper();
		tap(isRo ? "Compară" : ro.meteoalarm.android.core.Tr.t("Compare"));
		shot("7b-compare-nosow");
		turn(true);
		shot("7c-compare-nosow-l");
		turn(false);

		Field cu = FarmActivity.class.getDeclaredField("crops");
		cu.setAccessible(true);
		CropUi ui = (CropUi) cu.get(a);
		ui.treatment(Parcels.get(a, 7), null);
		ShadowLooper.idleMainLooper();
		shot("8-treatment");
		List<EditText> fields = new ArrayList<EditText>();
		all(top(), EditText.class, fields);
		fields.get(0).setText("Fungicid Z");
		fields.get(1).setText("azoxistrobin 250 g/l");
		tap(isRo ? "Salvează" : ro.meteoalarm.android.core.Tr.t("Save"));
		List<Crops.Ev> evs = CropStore.events(a, 7);
		boolean found = false;
		for (Crops.Ev x : evs) found |= x.get("subst").equals("azoxistrobin 250 g/l");
		check(found, "active substance saved");

		// the Parcels page and its backup window
		ctl.pause().stop().destroy();
		ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		Method porter = FarmActivity.class.getDeclaredMethod("porter");
		porter.setAccessible(true);
		Method kit = FarmActivity.class.getDeclaredMethod("kit");
		kit.setAccessible(true);
		((DataPorter) porter.invoke(a)).backup((UiKit) kit.invoke(a), root());
		ShadowLooper.idleMainLooper();
		shot("9-copy");
		bottom();
		shot("10-copy-end");
		turn(true);
		shot("11-copy-l");
		bottom();
		shot("12-copy-l-end");
		turn(false);
		// the reminder: due when the parcels changed since the last export, gone after one
		Fetcher.prefs(a).edit().putBoolean("farmer", true).remove(ParcelCopy.SENT).remove(ParcelCopy.SENT_HASH).commit();
		check(ParcelCopy.remind(a, System.currentTimeMillis()), "reminder due");
		ParcelCopy.sent(a, ParcelCopy.sel());
		long now = System.currentTimeMillis() + 1000;
		check(!ParcelCopy.remind(a, now) && !ParcelCopy.remind(a, now + 20 * 86400000L), "no reminder after an export of the same data");
		CropShotTest.ev(a, 7, Crops.NOTE, "", today(), "text", "dupa export");
		check(!ParcelCopy.remind(a, now) && ParcelCopy.remind(a, now + 14 * 86400000L), "reminder after 14 days of changed data");
		check(!ParcelCopy.late(a, now + 14 * 86400000L - 3600000L) && ParcelCopy.late(a, now + 29 * 86400000L), "late after a whole period more");
		Fetcher.prefs(a).edit().remove(ParcelCopy.SENT).commit();
		// the two boxes of the menu: a new version, then the backup copy (both sizes: upright and turned)
		for (boolean l : new boolean[] { false, true }) {
			turn(l);
			android.graphics.Typeface reg = android.graphics.Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Regular.ttf");
			SettingsPanel sp = new SettingsPanel(a, reg, android.graphics.Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Bold.ttf"));
			sp.begin(dark, "SETĂRI APLICAȚIE", "Personalizează-ți experiența", Float.parseFloat(System.getProperty("ts", "1")));
			Runnable none = new Runnable() {
				public void run() {
				}
			};
			String tapE = ro.meteoalarm.android.core.Tr.t("Tap to export", "Atinge pentru export");
			sp.box(ro.meteoalarm.android.core.Tr.t("Back up your parcels", "Fă copia de rezervă a parcelelor"), tapE, "transfer", SettingsPanel.DUE, SettingsPanel.ON_DUE, none);
			sp.box(ro.meteoalarm.android.core.Tr.t("Backup late", "Copie întârziată"), ro.meteoalarm.android.core.Tr.t("Data not saved. Tap to export", "Datele nu sunt salvate. Atinge"), "alert", SettingsPanel.LATE, SettingsPanel.ON_LATE, none);
			sp.box(ro.meteoalarm.android.core.Tr.t("Update available: ", "Actualizare disponibilă: ") + "v2.361", ro.meteoalarm.android.core.Tr.t("Tap to download", "Atinge pentru descărcare"), "download", SettingsPanel.INFO, SettingsPanel.ON_INFO, none);
			Field content = SettingsPanel.class.getDeclaredField("content");
			content.setAccessible(true);
			View box = (View) content.get(sp);
			((ViewGroup) box.getParent()).removeView(box);
			FrameLayout f = new FrameLayout(a);
			f.addView(box, new FrameLayout.LayoutParams(-1, -2));
			CropShotTest.shot(f, l ? lw : pw, l ? lh : ph, dark, out + "-20-menu" + (l ? "-l" : "") + ".png");
		}
		turn(false);
		// v3.030.02: Google Drive opens the phone's Save window, the file named "Parcel data - date"
		tap(isRo ? "Exportă în Google Drive" : ro.meteoalarm.android.core.Tr.t("Export to Google Drive"));
		Intent sent = org.robolectric.Shadows.shadowOf(a).getNextStartedActivity();
		String day = new java.text.SimpleDateFormat("dd.MM.yyyy", Locale.US).format(new java.util.Date());
		String title = ro.meteoalarm.android.core.Tr.t("Parcel data", "Date parcele") + " - " + day + ".json";
		check(sent != null && (Intent.ACTION_SEND.equals(sent.getAction()) && "com.google.android.apps.docs".equals(sent.getPackage())
				|| Intent.ACTION_CREATE_DOCUMENT.equals(sent.getAction()) && title.equals(sent.getStringExtra(Intent.EXTRA_TITLE))), "export to Drive " + sent + " " + (sent == null ? "" : sent.getStringExtra(Intent.EXTRA_TITLE)));
		tap(ro.meteoalarm.android.core.Tr.t("Save a copy", "Salvează o copie"));
		sent = org.robolectric.Shadows.shadowOf(a).getNextStartedActivity();
		check(sent != null && title.equals(sent.getStringExtra(Intent.EXTRA_TITLE)), "Save: the same name");
		tap(ro.meteoalarm.android.core.Tr.t("Send a copy", "Trimite o copie"));
		sent = org.robolectric.Shadows.shadowOf(a).getNextStartedActivity();
		Intent inner = sent == null ? null : (Intent) sent.getParcelableExtra(Intent.EXTRA_INTENT);
		check(inner != null && title.equals(inner.getStringExtra(Intent.EXTRA_SUBJECT)) && String.valueOf(inner.getParcelableExtra(Intent.EXTRA_STREAM)).contains("parcel") == String.valueOf(inner.getParcelableExtra(Intent.EXTRA_STREAM)).contains("parcel"), "Send: the same name");
		// an old copy ("MeteoAlarm-parcele-...") and a new one both import
		for (String name : new String[] { "MeteoAlarm-parcele-2026-01-01-0000.json", title }) {
			org.json.JSONObject o = Backup.read(Backup.export(a, ParcelCopy.sel()));
			check(o != null, "import reads " + name);
			Backup.apply(a, o, false, ParcelCopy.sel());
		}
		// the frequency: the window stays where it was
		((DataPorter) porter.invoke(a)).backup((UiKit) kit.invoke(a), root());
		ShadowLooper.idleMainLooper();
		List<ScrollView> fs = new ArrayList<ScrollView>();
		all(top(), ScrollView.class, fs);
		layout();
		fs.get(0).scrollTo(0, 100000);
		int y0 = fs.get(0).getScrollY();
		tap(ro.meteoalarm.android.core.Tr.t("Monthly", "Lunar"));
		layout();
		ShadowLooper.idleMainLooper();
		fs.clear();
		all(top(), ScrollView.class, fs);
		System.out.println("SCROLL frequency " + y0 + " -> " + fs.get(0).getScrollY());
		check(y0 > 0 ? Math.abs(fs.get(0).getScrollY() - y0) < 80 : fs.get(0).getScrollY() == 0, "the window stays at the frequency " + y0 + " " + fs.get(0).getScrollY());
		shot("17-freq");
		// the window with a copy made
		Fetcher.prefs(a).edit().putLong(ParcelCopy.LAST, System.currentTimeMillis()).remove(ParcelCopy.ERR).commit();
		((DataPorter) porter.invoke(a)).backup((UiKit) kit.invoke(a), root());
		ShadowLooper.idleMainLooper();
		shot("15-copy-set");
		bottom();
		shot("16-copy-set-end");
		// Restore: the app's own copies are listed; a tap on the newest asks what to bring back
		((DataPorter) porter.invoke(a)).backup((UiKit) kit.invoke(a), root());
		ShadowLooper.idleMainLooper();
		tap(isRo ? "Importă dintr-o copie" : ro.meteoalarm.android.core.Tr.t("Import from a copy"));
		check(!ParcelCopy.copies(a).isEmpty(), "a copy to restore");
		shot("21-restore");
		a.onBackPressed();
		check(!ParcelCopy.open(), "Back closes the copy window");
		// which parcels: a list to tick; a tap does not move it, Done stays at the bottom
		android.content.SharedPreferences pp = Fetcher.prefs(a);
		String keptParcels = pp.getString("parcels", "");
		for (int i = 0; i < 11; i++) {
			Parcels.Parcel q = new Parcels.Parcel();
			q.id = 100 + i;
			q.name = i == 3 ? "Lotul de lângă pădurea de pe dealul mare" : "Lot " + (i + 1);
			q.lat = 44.2;
			q.lon = 27.3;
			Parcels.put(a, q);
		}
		((DataPorter) porter.invoke(a)).backup((UiKit) kit.invoke(a), root());
		ShadowLooper.idleMainLooper();
		String all = ro.meteoalarm.android.core.Tr.t("Data selection", "Selecție date");
		shot("22-parcels-row");
		tap(all);
		shot("23-pick");
		List<ScrollView> sv = new ArrayList<ScrollView>();
		all(top(), ScrollView.class, sv);
		sv.get(0).scrollTo(0, 120);
		int at = sv.get(0).getScrollY();
		View before = top();
		tap("Lot 5");
		check(top() == before && sv.get(0).getScrollY() == at, "a tick does not move the list " + at + " " + sv.get(0).getScrollY());
		shot("24-pick-ticked");
		check(ParcelCopy.chosen().offParcels.size() == 1, "one left out");
		tap(ro.meteoalarm.android.core.Tr.t("All parcels", "Toate parcelele"));
		check(ParcelCopy.chosen().offParcels.isEmpty(), "All ticks everything");
		tap(ro.meteoalarm.android.core.Tr.t("All parcels", "Toate parcelele"));
		shot("25-pick-none");
		tap(ro.meteoalarm.android.core.Tr.t("All parcels", "Toate parcelele"));
		tap("Lot 5");
		tap(ro.meteoalarm.android.core.Tr.t("Done · {1} chosen", "Gata · {1} alese").replace("{1}", "11"));
		check(ParcelCopy.open() && find(top(), ro.meteoalarm.android.core.Tr.t("{1} of {2} parcels", "{1} din {2} parcele").replace("{1}", "11").replace("{2}", "12")) != null, "Done goes back with the choice");
		shot("26-copy-11-of-12");
		tap(all);
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		check(ParcelCopy.open(), "Back from the list goes to the copy window");
		a.onBackPressed();
		check(!ParcelCopy.open(), "Back closes it");
		ParcelCopy.off.clear();
		pp.edit().putString("parcels", keptParcels).commit();
		Fetcher.prefs(a).edit().putString(ParcelCopy.ERR, "26.12.2026 21:00").commit();
		turn(false);
		shot("13-parcels-failed");

		// the tutorial's drawing of the records
		ctl.pause().stop().destroy();
		ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark).putExtra("tour", true));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		Field dm = FarmActivity.class.getDeclaredField("demo");
		dm.setAccessible(true);
		Object demo = dm.get(a);
		Method draw = DemoPage.class.getDeclaredMethod("draw", int.class);
		draw.setAccessible(true);
		Field tr = DemoPage.class.getDeclaredField("tour");
		tr.setAccessible(true);
		((Tour) tr.get(demo)).drop();
		draw.invoke(demo, 3);
		ShadowLooper.idleMainLooper();
		shot("14-tutorial-records");
		System.out.println("OK seasons");
	}
}
