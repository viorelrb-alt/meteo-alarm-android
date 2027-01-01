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
import ro.meteoalarm.android.core.Tr;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * v3.030.02: the windows on the whole screen, what stays in place on a choice (Statistics), the buttons floating over
 * the list while ticking parcels, and the Terrain window with its tutorial.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class DragShotTest {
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
		// the test's window takes the turned screen's size too, else it lays the page out again as upright
		int w = l ? lw : pw, h = l ? lh : ph;
		RuntimeEnvironment.setQualifiers("ro-rRO-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (l ? "land" : "port") + "-xxhdpi");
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

	private static <T> void all(View v, Class<T> c, List<T> to) {
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), c, to);
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}

	private void layout() throws Exception {
		View r = root();
		int w = land ? lw : pw, h = land ? lh : ph;
		for (int k = 0; k < 2; k++) {
			r.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
			r.layout(0, 0, w, h);
			r.getViewTreeObserver().dispatchOnPreDraw();
			ShadowLooper.idleMainLooper();
		}
	}

	private TextView find(View in, String text) {
		List<TextView> l = new ArrayList<TextView>();
		all(in, TextView.class, l);
		for (TextView t : l) if (t.getText().toString().equals(text)) return t;
		return null;
	}

	private void tap(String text) throws Exception {
		TextView t = find(root(), text);
		check(t != null, "no text " + text);
		View v = t;
		while (v != null && !v.hasOnClickListeners()) v = (View) v.getParent();
		v.performClick();
		ShadowLooper.idleMainLooper();
		layout();
	}

	/** The tallest scrolling part of the top of the screen. */
	/** v3.030.02: scrolled to the end, the content stands over the (?) and the floating buttons, which do not touch. */
	private void over(String what, UiKit.Sheet w) throws Exception {
		if (!w.full) return; // v3.032.03: a small window has no floating buttons to stand under
		layout();
		ScrollView s = (ScrollView) get(w, "scroll");
		s.scrollTo(0, 100000);
		View body = (View) get(w, "body"), dock = (View) get(w, "dock"), q = (View) get(w, "about");
		int[] b = new int[2], d = new int[2], h = new int[2];
		body.getLocationInWindow(b);
		dock.getLocationInWindow(d);
		if (q != null) q.getLocationInWindow(h);
		int end = b[1] + body.getHeight() - body.getPaddingBottom();
		boolean buttons = dock.getHeight() > dock.getPaddingTop() + dock.getPaddingBottom();
		System.out.println("END " + what + " content " + end + " (?) " + h[1] + ".." + (q == null ? 0 : h[1] + q.getHeight()) + " buttons " + (buttons ? d[1] + dock.getPaddingTop() : -1) + " scroll " + s.getScrollY());
		List<TextView> words = new ArrayList<TextView>();
		all(dock, TextView.class, words);
		for (TextView t : words) check(t.getWidth() <= t.getPaint().measureText(t.getText().toString()) + t.getPaddingLeft() + t.getPaddingRight() + 6, what + ": " + t.getText() + " is as wide as its words, " + t.getWidth());
		// v3.040.03: beside the (?) the last row may stand lower, when nothing of it comes under (run-ends.sh measures that)
		check(!buttons || end <= d[1] + dock.getPaddingTop() + 1, what + ": the last row stands over the buttons");
		if (q != null && buttons) check(h[1] + q.getHeight() <= d[1] + dock.getPaddingTop() + 1, what + ": the (?) stands over the buttons");
	}

	/**
	 * v3.030.02 (Viorel 30.12: "the buttons must not be the whole width"): every button (a text with a background that is
	 * tapped) is only as wide as its words and the usual margin. Fails the test and names the button.
	 */
	private void narrow(String what, View in) {
		List<TextView> l = new ArrayList<TextView>();
		all(in, TextView.class, l);
		int wide = 0;
		StringBuilder who = new StringBuilder();
		for (TextView t : l) {
			if (t.getBackground() == null || !t.hasOnClickListeners() || t instanceof android.widget.EditText || t.getWidth() == 0 || t.getLayout() == null) continue;
			if (t.getLineCount() != 1 || t.getText().length() == 0) continue;
			float words = t.getPaint().measureText(t.getText().toString()) + t.getCompoundPaddingLeft() + t.getCompoundPaddingRight();
			if (t.getWidth() > Math.max(words, t.getMinimumWidth()) + 24 * 3) { // 24 dp: never more than the usual margin
				wide++;
				who.append(" [").append(t.getText()).append(' ').append(t.getWidth()).append(" > ").append((int) words).append(']');
			}
		}
		check(wide == 0, what + ": buttons wider than their words:" + who);
	}

	private ScrollView scroll() throws Exception {
		List<ScrollView> l = new ArrayList<ScrollView>();
		all(root().getChildAt(root().getChildCount() - 1), ScrollView.class, l);
		ScrollView best = null;
		for (ScrollView s : l) if (best == null || s.getHeight() > best.getHeight()) best = s;
		return best;
	}

	private static Object staticOf(Class<?> c, String f) throws Exception {
		Field x = c.getDeclaredField(f);
		x.setAccessible(true);
		return x.get(null);
	}

	private static Object callStatic(Class<?> c, String name, Object... args) throws Exception {
		for (Method m : c.getDeclaredMethods())
			if (m.getName().equals(name) && m.getParameterTypes().length == args.length) {
				m.setAccessible(true);
				return m.invoke(null, args);
			}
		throw new NoSuchMethodException(name);
	}

	private static Object get(Object o, String f) throws Exception {
		Field x = o.getClass().getDeclaredField(f);
		x.setAccessible(true);
		return x.get(o);
	}

	private static void set(Object o, String f, Object v) throws Exception {
		Field x = o.getClass().getDeclaredField(f);
		x.setAccessible(true);
		x.set(o, v);
	}

	private static Object call(Object o, String f, Class<?>[] c, Object... v) throws Exception {
		Method m = o.getClass().getDeclaredMethod(f, c);
		m.setAccessible(true);
		return m.invoke(o, v);
	}

	/** Scrolls so that AT stays on the screen, chooses, and checks the page did not move. */
	private void keeps(String choice, String what) throws Exception {
		layout();
		TextView t = find(root(), choice);
		check(t != null, "no choice " + choice);
		ScrollView s = scroll();
		View v = t;
		int y = 0;
		while (v != s.getChildAt(0) && v.getParent() instanceof View) {
			y += v.getTop();
			v = (View) v.getParent();
		}
		s.scrollTo(0, Math.max(0, y - 200));
		int before = s.getScrollY(), content = s.getChildAt(0).getHeight();
		shot(what + "-before");
		s.scrollTo(0, before);
		tap(choice);
		int after = scroll().getScrollY();
		System.out.println("SCROLL " + what + " " + before + " -> " + after + (scroll() == s ? " (same page)" : " (page built again)") + " content " + content + " -> " + scroll().getChildAt(0).getHeight() + " of " + s.getHeight());
		check(scroll() == s && after == before, what + " moved: " + before + " -> " + after);
		shot(what + "-after");
	}

	private Parcels.Parcel parcel(long id, String name, Activity app) {
		Parcels.Parcel p = new Parcels.Parcel();
		p.id = id;
		p.name = name;
		p.lat = 44.2;
		p.lon = 27.3;
		p.crop = "maize";
		p.sow = Agro.plus(String.format(Locale.US, "%tF", new java.util.Date()), -80);
		p.ctype = Agro.crop("maize").type;
		p.corners = new double[] { 44.199, 27.298, 44.199, 27.302, 44.202, 27.302, 44.202, 27.298 };
		Parcels.put(app, p);
		return p;
	}

	/** The farmer's Statistics, started anew upright or sideways. */
	private ActivityController<FarmActivity> start(ActivityController<FarmActivity> ctl, boolean l) throws Exception {
		ctl.pause().stop().destroy();
		land = l;
		RuntimeEnvironment.setQualifiers("ro-rRO-w" + (l ? lw : pw) / 3 + "dp-h" + (l ? lh : ph) / 3 + "dp-" + (l ? "land" : "port") + "-xxhdpi");
		ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("open", "stats").putExtra("id", 7L).putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		return ctl;
	}

	private String order(Activity x) throws Exception {
		Object pl0 = get(x, "plist");
		java.lang.reflect.Field lf = pl0.getClass().getDeclaredField("list");
		lf.setAccessible(true);
		StringBuilder b = new StringBuilder();
		for (Object q : (List<?>) lf.get(pl0)) b.append(((Parcels.Parcel) q).name).append(" | ");
		return b.toString();
	}

	private View rowAt(int idx) throws Exception {
		List<ViewGroup> g = new ArrayList<ViewGroup>();
		all(root(), ViewGroup.class, g);
		for (ViewGroup v : g) if (v.getClass().getName().endsWith("CardGrid")) {
			int c = 0;
			for (int i = 0; i < v.getChildCount(); i++) if (v.getChildAt(i).getClass().getName().contains("ParcelList$Row")) {
				if (c == idx) return v.getChildAt(i);
				c++;
			}
		}
		throw new AssertionError("no row " + idx);
	}

	private void touch(View row, int action, float x, float y, long t) {
		android.view.MotionEvent e = android.view.MotionEvent.obtain(t, t, action, x, y, 0);
		row.dispatchTouchEvent(e);
		e.recycle();
	}

	private Object plist() throws Exception {
		return get(a, "plist");
	}

	/** v3.030.04: the trial parcels: three, with seasons of history, removed alone. */
	private void probeCheck() throws Exception {
		int before = Parcels.real(a).size();
		ProbeParcels.add(a);
		check(Parcels.real(a).size() == before + 3, "three trial parcels added: " + Parcels.real(a).size());
		ProbeParcels.add(a);
		check(Parcels.real(a).size() == before + 3, "adding twice does not double them");
		List<Crops.Ev> evs = CropStore.events(a, ProbeParcels.FIRST);
		Agro.Days days = CropStore.days(a, ProbeParcels.FIRST);
		List<Crops.Season> ss = Crops.seasons(evs, days);
		StringBuilder b = new StringBuilder();
		for (Crops.Season x : ss) b.append(x.sow).append(">").append(x.harvest).append(" treats=").append(x.treats).append(" days=").append(x.days).append(" known=").append(x.known).append(" complete=").append(x.complete()).append("; ");
		System.out.println("DRAG probe seasons: " + b);
		check(ss.size() >= 3, "three seasons of history on PROBĂ 1: " + ss.size());
		for (Crops.Season x : ss) if (x.harvest.length() > 0) check(x.treats == 2 && x.complete(), "a closed season is complete with its treatments: " + x.sow);
		ui().attach(root());
		ui().seasons(Parcels.get(a, ProbeParcels.FIRST), new ArrayList<Integer>());
		layout();
		shot("probe-seasons");
		ui().closeSheet();
		ProbeParcels.remove(a);
		check(Parcels.real(a).size() == before, "only the trial parcels are removed");
		for (long id = ProbeParcels.FIRST; id <= ProbeParcels.LAST; id++) check(CropStore.events(a, id).isEmpty(), "no facts left");
	}

	private CropUi ui() throws Exception {
		Method m = FarmActivity.class.getDeclaredMethod("crops");
		m.setAccessible(true);
		return (CropUi) m.invoke(a);
	}

	/** Back with the finger down: the card returns, the ticking stays, the rest of the touch changes nothing. */
	private void backWhileDragging() throws Exception {
		java.lang.reflect.Field cf = FarmActivity.class.getDeclaredField("companion");
		cf.setAccessible(true);
		Companion robot = (Companion) cf.get(a);
		if (robot != null && robot.isOpen()) robot.close(); // the robot's open phone takes the first Back
		layout();
		String before = order(a);
		View r = rowAt(2);
		float x = r.getWidth() - 20, y = 100, step = r.getHeight() + 36;
		touch(r, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
		for (int i = 1; i <= 10; i++) touch(r, android.view.MotionEvent.ACTION_MOVE, x, y + step * 2.2f * i / 10, i * 10);
		check(!order(a).equals(before), "the card moved before Back");
		a.onBackPressed();
		touch(r, android.view.MotionEvent.ACTION_MOVE, x, y + step * 3.5f, 200);
		touch(r, android.view.MotionEvent.ACTION_UP, x, y + step * 3.5f, 300);
		System.out.println("DRAG back: " + before + " -> " + order(a) + " select=" + get(plist(), "select"));
		check(order(a).equals(before), "Back with the finger down gives the card back: " + order(a));
		check(Boolean.TRUE.equals(get(plist(), "select")), "the ticking stays after Back");
	}

	/** The finger near the bottom edge: the list scrolls by itself and the card follows. */
	private void edgeScroll() throws Exception {
		ScrollView sv = (ScrollView) get(plist(), "listSv");
		sv.scrollTo(0, 0);
		int[] at = new int[2];
		sv.getLocationOnScreen(at);
		View r = rowAt(0);
		float x = r.getWidth() - 20, y = 100;
		float low = at[1] + sv.getHeight() - 10; // inside the 72 dp zone
		touch(r, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
		for (int i = 1; i <= 30; i++) touch(r, android.view.MotionEvent.ACTION_MOVE, x, y + (low - y) * Math.min(1f, i / 5f), i * 10);
		int scrolled = sv.getScrollY();
		touch(r, android.view.MotionEvent.ACTION_UP, x, low, 400);
		System.out.println("DRAG edge: scrollY " + scrolled + " of " + (sv.getChildAt(0).getHeight() - sv.getHeight()) + ", " + order(a));
		check(scrolled > 0 || sv.getChildAt(0).getHeight() <= sv.getHeight(), "the list scrolled near the bottom edge");
	}

	private void edgeCols() throws Exception {
		ScrollView sv = (ScrollView) get(plist(), "listSv");
		sv.scrollTo(0, 0);
		int[] at = new int[2];
		sv.getLocationOnScreen(at);
		View r = rowAt(0);
		float x = r.getWidth() - 20, y = 100;
		float low = at[1] + sv.getHeight() - 10; // inside the 72 dp zone
		touch(r, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
		for (int i = 1; i <= 30; i++) touch(r, android.view.MotionEvent.ACTION_MOVE, x, y + (low - y) * Math.min(1f, i / 5f), i * 10);
		int scrolled = sv.getScrollY();
		touch(r, android.view.MotionEvent.ACTION_UP, x, low, 400);
		System.out.println("DRAG edge cols: scrollY " + scrolled + " of " + (sv.getChildAt(0).getHeight() - sv.getHeight()) + ", " + order(a));
		check(scrolled > 0 || sv.getChildAt(0).getHeight() <= sv.getHeight(), "two columns: the list scrolled near the bottom edge");
	}

	/** "Export to Google Drive": the Drive app gets the file, with its own name. */
	private void driveIntent() throws Exception {
		DataPorter dp = new DataPorter(a, false, 1, 2, null);
		Method m = DataPorter.class.getDeclaredMethod("shareData", String.class);
		m.setAccessible(true);
		org.robolectric.Shadows.shadowOf(a).clearNextStartedActivities();
		boolean ok = (Boolean) m.invoke(dp, "com.google.android.apps.docs");
		Intent i = org.robolectric.Shadows.shadowOf(a).getNextStartedActivity();
		System.out.println("DRAG drive: ok=" + ok + " " + i + " subject=" + (i == null ? null : i.getStringExtra(Intent.EXTRA_SUBJECT)));
		check(ok && i != null && Intent.ACTION_SEND.equals(i.getAction()) && "com.google.android.apps.docs".equals(i.getPackage()), "Drive gets the ACTION_SEND");
		check(i.getStringExtra(Intent.EXTRA_SUBJECT) != null && i.getStringExtra(Intent.EXTRA_SUBJECT).endsWith(".json"), "the file has its name");
		android.net.Uri u = (android.net.Uri) i.getParcelableExtra(Intent.EXTRA_STREAM);
		Robolectric.buildContentProvider(ApkProvider.class).create(u.getAuthority());
		java.io.InputStream in = a.getContentResolver().openInputStream(u);
		byte[] b = new byte[4096];
		int n = in.read(b);
		in.close();
		check(n > 20 && new String(b, 0, n, "UTF-8").contains("meteo-alarm-android"), "the address gives the data, not the app");
		check(u.toString().indexOf(' ') < 0 && u.toString().indexOf("%20") < 0, "no spaces in the address: " + u);
		android.database.Cursor dc = a.getContentResolver().query(u, null, null, null, null);
		check(dc != null && dc.moveToFirst() && dc.getString(dc.getColumnIndex("_display_name")).equals(i.getStringExtra(Intent.EXTRA_SUBJECT)), "the name asked for is the real one");
		dc.close();
		// the Log starts in Downloads, never in the folder of a saved copy
		Intent lg = SavePlace.at(a, "log", new Intent(Intent.ACTION_CREATE_DOCUMENT));
		Uri lu = (Uri) lg.getParcelableExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI);
		System.out.println("DRAG log starts at " + lu);
		check(lu != null && lu.toString().contains("Download"), "the first save of the log opens in Downloads");
	}

	/** v3.030.04: the log window (buttons as wide as their words), the import window without empty rows, the provider's columns. */
	private void panels() throws Exception {
		java.io.File lf = Log.exportFile(a);
		android.net.Uri u = ApkProvider.logUri(lf.getName());
		android.database.Cursor c = a.getContentResolver().query(u, new String[] { android.provider.OpenableColumns.SIZE, android.provider.OpenableColumns.DISPLAY_NAME }, null, null, null);
		check(c != null && c.moveToFirst() && c.getColumnCount() == 2 && c.getColumnName(0).equals("_size") && c.getString(1).equals(lf.getName()), "the provider gives the columns asked, in order");
		c.close();
		c = a.getContentResolver().query(u, null, null, null, null);
		check(c.moveToFirst() && c.getColumnCount() == 2 && c.getColumnName(0).equals("_display_name"), "no projection: name and size");
		c.close();
		BackupPanel.Done none = new BackupPanel.Done() {
			public void run(Backup.Sel sel, int b) {
			}
		};
		android.graphics.Typeface reg = android.graphics.Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Regular.ttf"), bold = android.graphics.Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Bold.ttf");
		BackupPanel lp = new BackupPanel(a, dark, reg, bold, null);
		lp.log(Log.export(a), none);
		shotDialog(lp, "win-log");
		ArrayList<TextView> l = new ArrayList<TextView>();
		all(((android.app.Dialog) get(lp, "d")).getWindow().getDecorView(), TextView.class, l);
		for (TextView t : l) if (t.getText().toString().contains(Tr.t("Share", "Trimite")) && t.isClickable()) {
			check(t.getWidth() < (land ? lw : pw) * 0.8f, "the log button is as wide as its words (" + t.getWidth() + ")");
			check(t.getLineCount() == 1, "the log button on one line");
		}
		((android.app.Dialog) get(lp, "d")).dismiss();
		BackupPanel xp = new BackupPanel(a, dark, reg, bold, null);
		xp.export(none);
		shotDialog(xp, "win-export");
		((android.app.Dialog) get(xp, "d")).dismiss();
		BackupPanel ip = new BackupPanel(a, dark, reg, bold, null);
		ip.imports(new org.json.JSONObject(Backup.export(a, ParcelCopy.sel())), "test", none);
		shotDialog(ip, "win-import");
		l.clear();
		all(((android.app.Dialog) get(ip, "d")).getWindow().getDecorView(), TextView.class, l);
		for (TextView t : l) check(!t.getText().toString().contains(Tr.t("not in the file", "nu e în fișier")), "no empty rows");
		((android.app.Dialog) get(ip, "d")).dismiss();
		BackupPanel ep = new BackupPanel(a, dark, reg, bold, null);
		ep.imports(new org.json.JSONObject(), "test", none);
		shotDialog(ep, "win-import-empty");
		l.clear();
		all(((android.app.Dialog) get(ep, "d")).getWindow().getDecorView(), TextView.class, l);
		boolean said = false;
		for (TextView t : l) said |= t.getText().toString().equals(Tr.t("Nothing to import in this file", "Nu e nimic de importat în acest fișier"));
		check(said, "an empty file says so");
		((android.app.Dialog) get(ep, "d")).dismiss();
	}

	private void shotDialog(BackupPanel p, String name) throws Exception {
		View v = ((android.app.Dialog) get(p, "d")).getWindow().getDecorView();
		CropShotTest.shot(v, land ? lw : pw, land ? lh : ph, dark, out + "-" + name + ".png");
	}

	/** Screen off 10 s while another screen of the app is open: the main page does not close. */
	private void keepOpen() throws Exception {
		MainActivity m = Robolectric.buildActivity(MainActivity.class).setup().get();
		Method q = MainActivity.class.getDeclaredMethod("quitAfterScreenOff");
		q.setAccessible(true);
		check(MainActivity.subs > 0, "the farmer page counts as open (" + MainActivity.subs + ")");
		q.invoke(m);
		check(!m.isFinishing(), "main page stays while the farmer page is open");
		int keep = MainActivity.subs;
		MainActivity.subs = 0;
		q.invoke(m);
		check(m.isFinishing(), "main page closes when nothing else is open");
		MainActivity.subs = keep;
	}

	/** v3.030.04: the choice of parcels survives the screen being built again under the save window (a second DataPorter saves the same choice). */
	private void selKept() throws Exception {
		int all = Parcels.real(a).size();
		Backup.Sel sel = Backup.Sel.all();
		sel.offParcels.add(7L);
		Field f = DataPorter.class.getDeclaredField("exportSel");
		f.setAccessible(true);
		f.set(null, sel); // a static: fails on the old code, where it belonged to one screen
		DataPorter second = new DataPorter(a, false, 1, 2, null); // the rebuilt screen
		Method m = DataPorter.class.getDeclaredMethod("saveData", Uri.class);
		m.setAccessible(true);
		File out = File.createTempFile("sel", ".json");
		m.invoke(second, Uri.fromFile(out));
		java.io.FileInputStream in = new java.io.FileInputStream(out);
		byte[] b = new byte[(int) out.length()];
		in.read(b);
		in.close();
		int n = Backup.fileParcels(new org.json.JSONObject(new String(b, "UTF-8"))).size();
		System.out.println("DRAG selKept: all=" + all + " saved=" + n);
		check(n == all - 1, "the file has the chosen parcels only (" + n + " of " + all + ")");
		f.set(null, Backup.Sel.all());
	}

	/** Scrolls the panel's list so that T is at the top of what shows. */
	private void scrollTo(View panel, View t) throws Exception {
		ArrayList<ScrollView> l = new ArrayList<ScrollView>();
		all(panel, ScrollView.class, l);
		for (ScrollView sv : l) {
			int y = 0;
			View v = t;
			while (v != null && v != sv) {
				y += v.getTop();
				v = v.getParent() instanceof View ? (View) v.getParent() : null;
			}
			if (v == sv) {
				sv.scrollTo(0, Math.max(0, y - 160));
				return;
			}
		}
	}

	/** v3.030.04: the Settings panel with the "Trial parcels" box (Farmer mode), off and on. */
	private void settingsBox() throws Exception {
		MainActivity m = Robolectric.buildActivity(MainActivity.class).setup().get();
		Fetcher.prefs(m).edit().putBoolean("farmer", true).commit();
		m.onMenu();
		ShadowLooper.idleMainLooper();
		{
			View sp = (View) get(m, "settings");
			ArrayList<TextView> l = new ArrayList<TextView>();
			all(sp, TextView.class, l);
			TextView t = null;
			for (TextView x : l) if (x.getText().toString().equals(Tr.t("Trial parcels", "Parcele de probă"))) t = x;
			check(t != null, "the Trial parcels box is in the Settings");
			scrollTo(sp, t);
			CropShotTest.shot(sp, land ? lw : pw, land ? lh : ph, dark, out + "-settings-off.png");
			View row = t;
			while (row != null && !row.isClickable()) row = (View) row.getParent();
			row.performClick();
			ShadowLooper.idleMainLooper();
			l.clear();
			all((View) get(m, "settings"), TextView.class, l);
			for (TextView x : l) if (x.getText().toString().equals(Tr.t("Trial parcels", "Parcele de probă"))) t = x;
			scrollTo((View) get(m, "settings"), t);
			CropShotTest.shot((View) get(m, "settings"), land ? lw : pw, land ? lh : ph, dark, out + "-settings-on.png");
			check(ProbeParcels.has(m), "the box adds the trial parcels");
			l.clear();
			all((View) get(m, "settings"), TextView.class, l);
			for (TextView x : l) if (x.getText().toString().equals(Tr.t("Trial parcels", "Parcele de probă"))) t = x;
			row = t;
			while (row != null && !row.isClickable()) row = (View) row.getParent();
			row.performClick();
			ShadowLooper.idleMainLooper();
			check(!ProbeParcels.has(m), "the box removes them");
		}
	}

	/** v3.030.05 (Viorel 30.12): the switches and choices of the Settings change in place: the window is not built again and nothing moves. */
	private void switchStay() throws Exception {
		RuntimeEnvironment.setQualifiers("ro-rRO-w" + (land ? lw : pw) / 3 + "dp-h" + (land ? lh : ph) / 3 + "dp-" + (land ? "land" : "port") + "-xxhdpi");
		MainActivity m = Robolectric.buildActivity(MainActivity.class).setup().get();
		Fetcher.prefs(m).edit().putBoolean("farmer", true).putBoolean("menuTwo", false).commit();
		ProbeParcels.remove(m);
		ro.meteoalarm.android.Demo3.set(m, false);
		m.onMenu();
		ShadowLooper.idleMainLooper();
		View sp = (View) get(m, "settings");
		ScrollView sv = (ScrollView) get(sp, "scroll");
		View decor = m.getWindow().getDecorView();
		int dw = land ? lw : pw, dh = land ? lh : ph;
		decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
		decor.layout(0, 0, dw, dh);
		sv.scrollTo(0, 100000);
		decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
		decor.layout(0, 0, dw, dh);
		String[] what = { Tr.t("Trial parcels", "Parcele de probă"), Tr.t("Fermier 3.0 · in progress", "Fermier 3.0 · în lucru"), Tr.t("Night clock", "Ceas noapte"), Tr.t("Screen on", "Ecran aprins"), "°F", "24 h",
				Tr.t("Disease risk alert", "Alertă risc de boală"), Tr.t("Update mode", "Mod actualizare"), Tr.t("Tutorial", "Tutorial") };
		final int firstExpand = what.length - 2; // the last two open a list under them: what is under them moves by design
		for (int i = 0; i <= what.length; i++) {
			ArrayList<View> before = new ArrayList<View>();
			ViewGroup content = (ViewGroup) sv.getChildAt(0);
			collect(content, before);
			int[] tops = new int[what.length];
			ArrayList<TextView> l = new ArrayList<TextView>();
			all((View) get(m, "settings"), TextView.class, l);
			for (int k = 0; k < what.length; k++) for (TextView x : l) if (x.getText().toString().equals(what[k])) tops[k] = absTop(x);
			int y = sv.getScrollY();
			View target = null;
			if (i < what.length) {
				for (TextView x : l) if (x.getText().toString().equals(what[i])) target = x;
				if (target == null) {
					check(false, "the row " + what[i] + " is in the Settings");
					continue;
				}
				View row = target;
				while (row != null && !row.isClickable() && row.getParent() instanceof View) row = (View) row.getParent();
				check(row != null && row.isEnabled(), "the row " + what[i] + " can be tapped");
				row.performClick();
			} else {
				ArrayList<View> dv = new ArrayList<View>();
				collect(content, dv);
				for (View v : dv) if (Tr.t(ro.meteoalarm.android.core.WxIcon.SET_NAMES[1][0], ro.meteoalarm.android.core.WxIcon.SET_NAMES[1][1]).equals(String.valueOf(v.getContentDescription()))) target = v;
				check(target != null, "the icon theme dots are in the Settings");
				if (target == null) continue;
				target.performClick();
			}
			ShadowLooper.idleMainLooper();
			decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
			decor.layout(0, 0, dw, dh);
			ViewGroup c2 = (ViewGroup) sv.getChildAt(0);
			ArrayList<View> after = new ArrayList<View>();
			collect(c2, after);
			int same = 0;
			for (View v : before) if (after.contains(v)) same++;
			String n = i < what.length ? what[i] : "icon theme";
			System.out.println("DRAG switch " + n + ": views " + same + "/" + before.size() + ", scroll " + y + " -> " + sv.getScrollY());
			check(same == before.size() && after.size() == before.size(), "the window is not built again after " + n + ": " + same + "/" + before.size());
			check(sv.getScrollY() == y, "the list stays where it was after " + n + ": " + y + " -> " + sv.getScrollY());
			l.clear();
			all((View) get(m, "settings"), TextView.class, l);
			for (int k = 0; k < 0; k++) for (TextView x : l) if (x.getText().toString().equals(what[k])) System.out.println("DRAGDBG " + what[k] + " top " + absTop(x) + " vis " + x.getVisibility() + " shown " + x.isShown() + " h " + x.getHeight());
			for (int k = 0; k < what.length; k++) for (TextView x : l) if (x.getText().toString().equals(what[k]) && i < firstExpand) check(absTop(x) == tops[k], "the row " + what[k] + " does not move after " + n + ": " + tops[k] + " -> " + absTop(x));
		}
		check(ro.meteoalarm.android.Demo3.on(m), "Fermier 3.0 is on");
		// Fermier 3.0 on: "Trial parcels" stays, grey and not tappable
		ArrayList<TextView> l = new ArrayList<TextView>();
		all((View) get(m, "settings"), TextView.class, l);
		for (TextView x : l) if (x.getText().toString().equals(Tr.t("Trial parcels", "Parcele de probă"))) {
			View row = x;
			while (row != null && row.isEnabled() && row.getParent() instanceof View) row = (View) row.getParent();
			check(row != null && !row.isEnabled(), "the Trial parcels row is grey and not tappable while Fermier 3.0 is on");
		}
		for (int st = 0; st < 2; st++) {
			ArrayList<TextView> fl = new ArrayList<TextView>();
			all((View) get(m, "settings"), TextView.class, fl);
			for (TextView x : fl) if (x.getText().toString().equals(Tr.t("Fermier 3.0 · in progress", "Fermier 3.0 · în lucru"))) scrollTo((View) get(m, "settings"), x);
			CropShotTest.shot((View) get(m, "settings"), land ? lw : pw, land ? lh : ph, dark, out + "-f3row-" + (st == 0 ? "on" : "off") + (land ? "-l" : "") + ".png");
			ro.meteoalarm.android.Demo3.set(m, false);
			m.onMenu();
			ShadowLooper.idleMainLooper();
		}
		ro.meteoalarm.android.Demo3.set(m, false);
		ProbeParcels.remove(m);
		check(!ProbeParcels.has(m), "the trial parcels are gone again");
	}

	/** v3.030.05 (Viorel 30.12): a switch or a tap that builds a page again keeps its place: the list of countries, the parcel's edit page. */
	private void pagesStay() throws Exception {
		// the edit page of the parcel: a tap on the maturity builds the page again
		Method se = FarmActivity.class.getDeclaredMethod("showEdit", Parcels.Parcel.class);
		se.setAccessible(true);
		se.invoke(a, Parcels.get(a, 7));
		layout();
		ScrollView sv = UiKit.firstScroll(root());
		check(sv != null, "the edit page has a scroll");
		sv.scrollTo(0, 100000);
		layout();
		int y = sv.getScrollY();
		View chip = null;
		ArrayList<View> vs = new ArrayList<View>();
		collect(root(), vs);
		for (View v : vs) if (v.getContentDescription() != null && v.getContentDescription().toString().startsWith(Tr.t("Maturity", "Maturitate") + " ") && v.isClickable()) chip = v;
		check(chip != null, "the maturity chips are on the edit page");
		chip.performClick();
		layout();
		ScrollView sv2 = UiKit.firstScroll(root());
		System.out.println("DRAG edit page: scroll " + y + " -> " + sv2.getScrollY());
		check(sv2.getScrollY() == y, "the edit page keeps its place after a tap: " + y + " -> " + sv2.getScrollY());
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		// the lists of countries: the automatic list switch builds the window again
		android.graphics.Typeface reg = android.graphics.Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Regular.ttf"), bold = android.graphics.Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Bold.ttf");
		ListsPanel lp = new ListsPanel(a, dark, reg, bold, null);
		lp.show();
		final View dec = ((android.app.Dialog) get(lp, "d")).getWindow().getDecorView();
		relay(dec);
		ScrollView ls = UiKit.firstScroll(dec);
		if (ls == null) {
			System.out.println("DRAG lists: no scroll (wide)");
			return;
		}
		ls.scrollTo(0, 100000);
		relay(dec);
		int ly = ls.getScrollY();
		vs.clear();
		collect(dec, vs);
		View auto = null;
		for (View v : vs) if (v.getContentDescription() != null && v.getContentDescription().toString().startsWith(Tr.t("Download automatically when I arrive in another country", "Descarcă automat când ajung în altă țară"))) auto = v;
		check(auto != null, "the automatic list row is in the lists window");
		auto.performClick();
		relay(dec);
		ScrollView ls2 = UiKit.firstScroll(dec);
		System.out.println("DRAG lists: scroll " + ly + " -> " + ls2.getScrollY());
		check(ls2.getScrollY() == ly, "the lists window keeps its place after the switch: " + ly + " -> " + ls2.getScrollY());
		Places.auto(a, false);
		// Statistics built again (a chip, a tab): the scroll is back BEFORE the first frame, not after it (post)
		Method ss = FarmActivity.class.getDeclaredMethod("showStats", long.class);
		ss.setAccessible(true);
		ss.invoke(a, 7L);
		layout();
		ScrollView st = UiKit.firstScroll(root());
		check(st != null, "Statistics has a scroll");
		st.scrollTo(0, 100000);
		layout();
		int sy = st.getScrollY();
		ss.invoke(a, 7L);
		View r = root();
		int rw = land ? lw : pw, rh = land ? lh : ph;
		r.measure(View.MeasureSpec.makeMeasureSpec(rw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(rh, View.MeasureSpec.EXACTLY));
		r.layout(0, 0, rw, rh);
		r.getViewTreeObserver().dispatchOnPreDraw(); // the first frame: no waiting for the message queue
		ScrollView st2 = UiKit.firstScroll(root());
		System.out.println("DRAG stats first frame: scroll " + sy + " -> " + st2.getScrollY());
		check(sy == 0 || st2.getScrollY() == sy, "Statistics is at its place in the first frame: " + sy + " -> " + st2.getScrollY());
		ShadowLooper.idleMainLooper();
		// Fermier 3.0 page built again: the same, in the first frame
		Demo3.set(a, true);
		Method f3 = FarmActivity.class.getDeclaredMethod("showFarm3", long.class, int.class);
		f3.setAccessible(true);
		f3.invoke(a, 7L, 0);
		layout();
		ScrollView fs = UiKit.firstScroll(root());
		if (fs != null) {
			fs.scrollTo(0, 100000);
			layout();
			int fy = fs.getScrollY();
			f3.invoke(a, 7L, 0);
			View fr = root();
			fr.measure(View.MeasureSpec.makeMeasureSpec(rw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(rh, View.MeasureSpec.EXACTLY));
			fr.layout(0, 0, rw, rh);
			fr.getViewTreeObserver().dispatchOnPreDraw();
			ScrollView fs2 = UiKit.firstScroll(root());
			System.out.println("DRAG farm3 first frame: scroll " + fy + " -> " + fs2.getScrollY());
			check(fy == 0 || fs2.getScrollY() == fy, "Fermier 3.0 is at its place in the first frame: " + fy + " -> " + fs2.getScrollY());
			ShadowLooper.idleMainLooper();
		} else System.out.println("DRAG farm3: no scroll");
		Demo3.set(a, false);
		Method hm = FarmActivity.class.getDeclaredMethod("home");
		hm.setAccessible(true);
		hm.invoke(a);
		layout();
	}

	private void relay(View decor) {
		int dw = land ? lw : pw, dh = land ? lh : ph;
		for (int k = 0; k < 2; k++) {
			decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
			decor.layout(0, 0, dw, dh);
			decor.getViewTreeObserver().dispatchOnPreDraw();
			ShadowLooper.idleMainLooper();
		}
	}

	private static void collect(View v, List<View> to) {
		to.add(v);
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), to);
	}

	private static int absTop(View v) {
		int[] at = new int[2];
		v.getLocationInWindow(at);
		return at[1];
	}

	/** v3.030.04 (Viorel 30.12): the automatic copies leave the trial parcels out; the copies made by hand keep them. */
	private void autoCopy() throws Exception {
		int own = Parcels.real(a).size();
		ProbeParcels.add(a);
		org.json.JSONObject auto = new org.json.JSONObject(Backup.export(a, ParcelCopy.autoSel()));
		org.json.JSONObject hand = new org.json.JSONObject(Backup.export(a, ParcelCopy.chosen()));
		int na = Backup.fileParcels(auto).size(), nh = Backup.fileParcels(hand).size();
		System.out.println("DRAG autoCopy: own=" + own + " auto=" + na + " hand=" + nh);
		check(na == own, "the automatic copy holds only the farmer's parcels: " + na);
		check(nh == own + 3, "the copy by hand keeps the trial ones: " + nh);
		org.json.JSONObject cf = auto.optJSONObject("cropFiles");
		for (long id = ProbeParcels.FIRST; id <= ProbeParcels.LAST; id++) {
			check(cf == null || !cf.has(String.valueOf(id)), "no history of PROBĂ " + id + " in the automatic copy");
			check(hand.optJSONObject("cropFiles").has(String.valueOf(id)), "the history of PROBĂ " + id + " is in the copy by hand");
		}
		// only trial parcels: no automatic copy is made
		String keep = Fetcher.prefs(a).getString("parcels", "");
		Fetcher.prefs(a).edit().putString("parcels", "").commit();
		ProbeParcels.add(a);
		int before = ParcelCopy.copies(a).size();
		ParcelCopy.run(a);
		check(ParcelCopy.copies(a).size() == before, "only trial parcels: no automatic copy");
		ProbeParcels.remove(a);
		Fetcher.prefs(a).edit().putString("parcels", keep).commit();
		ProbeParcels.remove(a);
		check(Parcels.real(a).size() == own, "back to the farmer's own parcels: " + Parcels.real(a).size());
		// with own parcels as well: the copy is made, without the trial ones
		for (File old : ParcelCopy.copies(a)) old.delete(); // none yet: the first copy is made at once
		ProbeParcels.add(a);
		ParcelCopy.run(a);
		java.util.List<File> cs = ParcelCopy.copies(a);
		check(cs.size() == 1, "own and trial parcels: an automatic copy is made");
		java.io.FileInputStream in = new java.io.FileInputStream(cs.get(0));
		byte[] b = new byte[(int) cs.get(0).length()];
		in.read(b);
		in.close();
		check(Backup.fileParcels(new org.json.JSONObject(new String(b, "UTF-8"))).size() == own, "the file written holds only the own parcels");
		ProbeParcels.remove(a);
	}

	/** Back from the farmer's page when it is the only activity: the main page opens. */
	private void taskRoot() throws Exception {
		org.robolectric.Shadows.shadowOf(a).clearNextStartedActivities();
		org.robolectric.Shadows.shadowOf(a).setIsTaskRoot(true);
		a.finish();
		Intent i = org.robolectric.Shadows.shadowOf(a).getNextStartedActivity();
		System.out.println("DRAG taskroot: " + i);
		check(i != null && i.getComponent() != null && i.getComponent().getClassName().endsWith("MainActivity"), "the main page opens");
		org.robolectric.Shadows.shadowOf(a).setIsTaskRoot(false);
	}

	/** v3.030.04: sideways two columns: the card goes where the finger is, with the finger down. */
	private void dragCols() throws Exception {
		String before = order(a);
		View r = rowAt(1), t = rowAt(4);
		float x = r.getWidth() - 20, y = 100;
		float dx = t.getLeft() - r.getLeft(), dy = t.getTop() - r.getTop();
		System.out.println("DRAG cols row " + r.getWidth() + "x" + r.getHeight() + " to " + dx + "," + dy);
		touch(r, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
		for (int i = 1; i <= 20; i++) touch(r, android.view.MotionEvent.ACTION_MOVE, x + dx * i / 20, y + dy * i / 20, i * 10);
		touch(r, android.view.MotionEvent.ACTION_UP, x + dx, y + dy, 300);
		String after = order(a);
		System.out.println("DRAG cols: " + before + " -> " + after);
		String[] b = before.split(" \\| "), c = after.split(" \\| ");
		// the finger ends in the edge zone of this small screen, so the list scrolls under it too: the card went on past its cell
		int to = Arrays.asList(c).indexOf(b[1]);
		check(to != 1 && c.length == b.length, "two columns: the card moved to another cell: " + after);
	}

	/** v3.030.05: the lifted card's outline is whole: on each of the four sides the pixel is the outline, not the card's fill or the page. */
	static void outline(String png, View r, String what) throws Exception {
		java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.File(png));
		int[] at = new int[2];
		r.getLocationInWindow(at);
		int x0 = at[0], y0 = at[1], x1 = x0 + r.getWidth(), y1 = y0 + r.getHeight(), xm = (x0 + x1) / 2, ym = (y0 + y1) / 2;
		int bg = img.getRGB(2, 2);
		int[][] sides = { { xm, y0 + 3 }, { xm, y1 - 4 }, { x0 + 3, y0 + r.getHeight() / 5 }, { x1 - 4, y0 + r.getHeight() / 5 } };
		String[] names = { "top", "bottom", "left", "right" };
		for (int i = 0; i < 4; i++) {
			if (sides[i][0] < 0 || sides[i][1] < 0 || sides[i][0] >= img.getWidth() || sides[i][1] >= img.getHeight())
				throw new AssertionError(what + ": the " + names[i] + " side is off the picture: " + sides[i][0] + "," + sides[i][1] + " of " + img.getWidth() + "x" + img.getHeight());
			int px = img.getRGB(sides[i][0], sides[i][1]);
			int d = Math.abs(((px >> 16) & 255) - ((bg >> 16) & 255)) + Math.abs(((px >> 8) & 255) - ((bg >> 8) & 255)) + Math.abs((px & 255) - (bg & 255));
			System.out.println("OUTLINE " + what + " " + names[i] + " " + Integer.toHexString(px) + " bg " + Integer.toHexString(bg) + " d=" + d);
			if (d < 120) throw new AssertionError(what + ": the " + names[i] + " side of the outline is missing (" + Integer.toHexString(px) + ")");
		}
	}

	/** v3.030.05 (Viorel 30.12): a card dragged far below or above the list stops at its ends and keeps its colour (no white sheet). */
	private void lift(String o) throws Exception {
		ScrollView sv = (ScrollView) get(plist(), "listSv");
		ViewGroup rows = (ViewGroup) get(plist(), "rows");
		int n = rows.getChildCount();
		for (int pass = 0; pass < 2; pass++) {
			sv.scrollTo(0, 0);
			View r = rowAt(pass == 0 ? 0 : n - 1);
			int hh = land ? lh : ph; // the finger stays on the screen, as on a phone: at its lower or upper edge
			float x = r.getWidth() - 20, y = hh / 2f, far = pass == 0 ? hh / 2f - 30 : -(hh / 2f - 30);
			touch(r, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
			for (int i = 1; i <= 40; i++) {
				touch(r, android.view.MotionEvent.ACTION_MOVE, x, y + far * Math.min(1f, i / 8f), i * 10);
				layout(); // the phone lays out between two touches
			}
			float slack = 12;
			float top = r.getTop() + r.getTranslationY(), bottom = r.getBottom() + r.getTranslationY();
			System.out.println("DRAGDBG left=" + r.getLeft() + " top=" + r.getTop() + " tx=" + r.getTranslationX() + " ty=" + r.getTranslationY() + " w=" + r.getWidth() + " rowsW=" + rows.getWidth() + " scrollY=" + sv.getScrollY());
			System.out.println("DRAG lift " + (pass == 0 ? "down" : "up") + o + ": card " + top + ".." + bottom + " of 0.." + rows.getHeight() + ", cards " + n);
			check(top >= -slack && bottom <= rows.getHeight() + slack, "the lifted card stays inside the list: " + top + ".." + bottom + " of " + rows.getHeight());
			sv.scrollTo(0, pass == 0 ? 100000 : 0); // the card is at the end of the list: its end is on the screen
			{ // and the whole card, below the title row
				shot("lift-probe");
				int[] ca = new int[2], sa = new int[2];
				r.getLocationInWindow(ca);
				sv.getLocationInWindow(sa);
				if (ca[1] < sa[1]) sv.scrollBy(0, ca[1] - sa[1] - 12);
				else if (ca[1] + r.getHeight() > sa[1] + sv.getHeight()) sv.scrollBy(0, ca[1] + r.getHeight() - sa[1] - sv.getHeight() + 12);
			}
			shot("lift-" + (pass == 0 ? "down" : "up") + o);
			outline(out + "-lift-" + (pass == 0 ? "down" : "up") + o + ".png", r, "Parcels " + (pass == 0 ? "bottom" : "top") + o);
			touch(r, android.view.MotionEvent.ACTION_UP, x, y + far, 300);
		}
	}

	/** v3.030.05: a stand-in for the phone's storage provider: the folder "Test Meteo" with the files of FOLDER. */
	public static class FakeDocs extends android.content.ContentProvider {
		static java.io.File folder;

		public Object $$robo$getData() { // the instrumented class of the test classpath asks for it
			return null;
		}

		public boolean onCreate() {
			return true;
		}

		public android.database.Cursor query(android.net.Uri u, String[] cols, String sel, String[] args, String order) {
			android.database.MatrixCursor c = new android.database.MatrixCursor(cols);
			if (!u.getPath().endsWith("/children")) return c;
			java.io.File[] all = folder.listFiles();
			if (all != null) for (java.io.File f : all) {
				Object[] row = new Object[cols.length];
				for (int i = 0; i < cols.length; i++) {
					if (cols[i].equals("document_id")) row[i] = "primary:Test Meteo/" + f.getName();
					else if (cols[i].equals("_display_name")) row[i] = f.getName();
					else if (cols[i].equals("last_modified")) row[i] = f.lastModified();
					else if (cols[i].equals("_size")) row[i] = f.length();
					else if (cols[i].equals("mime_type")) row[i] = f.isDirectory() ? "vnd.android.document/directory" : "application/json";
				}
				c.addRow(row);
			}
			return c;
		}

		public android.os.ParcelFileDescriptor openFile(android.net.Uri u, String mode) throws java.io.FileNotFoundException {
			String id = android.provider.DocumentsContract.getDocumentId(u);
			return android.os.ParcelFileDescriptor.open(new java.io.File(folder, id.substring(id.lastIndexOf('/') + 1)), android.os.ParcelFileDescriptor.MODE_READ_ONLY);
		}

		public String getType(android.net.Uri u) {
			return "application/json";
		}

		public android.net.Uri insert(android.net.Uri u, android.content.ContentValues v) {
			return null;
		}

		public int delete(android.net.Uri u, String s, String[] a) {
			return 0;
		}

		public int update(android.net.Uri u, android.content.ContentValues v, String s, String[] a) {
			return 0;
		}
	}

	/** v3.030.05 (Viorel 30.12): once the folder is allowed, Import lists every copy in it (newest first), not the foreign .json; a lost permission says so. */
	private void folderCopies() throws Exception {
		java.io.File dir = java.nio.file.Files.createTempDirectory("testmeteo").toFile();
		FakeDocs.folder = dir;
		org.robolectric.Robolectric.buildContentProvider(FakeDocs.class).create("com.android.externalstorage.documents");
		String text = Backup.export(a);
		long now = System.currentTimeMillis();
		String[][] files = { { "Date parcele - 30.12.2026 (1).json", "n" }, { "Date parcele - 30.12.2026.json", "n" }, { "MeteoAlarm-parcele-2026-11-02-0900.json", "o" },
				{ "jurnal.json", "x" }, { "alta.txt", "t" }, { "stricat.json", "b" } };
		for (int i = 0; i < files.length; i++) {
			java.io.File f = new java.io.File(dir, files[i][0]);
			java.nio.file.Files.write(f.toPath(), (files[i][1].equals("x") ? "{\"altceva\":1}" : files[i][1].equals("b") ? "{ nu e json" : files[i][1].equals("t") ? "text" : text).getBytes("UTF-8"));
			f.setLastModified(now - i * 3600000L);
		}
		android.net.Uri tree = android.provider.DocumentsContract.buildTreeDocumentUri("com.android.externalstorage.documents", "primary:Test Meteo");
		ParcelCopy.keepTree(a, tree);
		check(ParcelCopy.treeKept(a), "the folder is kept");
		ParcelCopy.Scan sc = ParcelCopy.scan(a);
		StringBuilder nm = new StringBuilder();
		for (ParcelCopy.Found f : sc.list) nm.append(f.name).append(" | ");
		System.out.println("DRAG folder: " + nm + " lost=" + sc.lost);
		check(!sc.lost && sc.list.size() == 3 && sc.list.get(0).name.equals("Date parcele - 30.12.2026 (1).json") && sc.list.get(2).name.startsWith("MeteoAlarm-parcele-2026"),
				"the three copies, newest first, no foreign file: " + nm);
		check(sc.list.get(0).parcels > 0, "the number of parcels is read");
		// a permission the phone dropped: the folder is lost, the saving is not stopped
		a.getContentResolver().releasePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
		check(ParcelCopy.scan(a).lost && !ParcelCopy.treeKept(a), "a dropped permission is a lost folder");
		ParcelCopy.keepTree(a, tree);
	}

	/** Waits for the folder's copies to come into the Import window. */
	private void waitFolder() throws Exception {
		for (int i = 0; i < 60; i++) {
			Thread.sleep(50);
			ShadowLooper.idleMainLooper();
		}
	}

	/** v3.030.04: a card dragged with the finger down goes over as many places as the finger does; a cancel gives it back. */
	private void dragCheck() throws Exception {
		String before = order(a);
		View r = rowAt(1);
		System.out.println("DRAG row " + r.getWidth() + "x" + r.getHeight() + " " + r.getClass().getName());
		float x = r.getWidth() - 20, y = 100, step = r.getHeight() + 36, t = 1000;
		touch(r, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
		for (int i = 1; i <= 20; i++) touch(r, android.view.MotionEvent.ACTION_MOVE, x, y + step * 3.2f * i / 20, i * 10);
		touch(r, android.view.MotionEvent.ACTION_UP, x, y + step * 3.2f, 300);
		String after = order(a);
		Object pl0 = get(a, "plist");
		java.lang.reflect.Field lf = pl0.getClass().getDeclaredField("list");
		lf.setAccessible(true);
		StringBuilder lb = new StringBuilder();
		for (Object q : (List<?>) lf.get(pl0)) lb.append(((Parcels.Parcel) q).name).append(" | ");
		System.out.println("DRAG inner list " + lb + " ty=" + r.getTranslationY() + " sel=" + get(pl0, "select"));
		System.out.println("DRAG down 3 places: " + before + " -> " + after);
		String[] b = before.split(" \\| "), c = after.split(" \\| ");
		check(c[4].equals(b[1]) && c[1].equals(b[2]), "the card passed 3 places: " + after);
		// up again, 2 places
		before = after;
		View r2 = rowAt(4);
		touch(r2, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
		for (int i = 1; i <= 20; i++) touch(r2, android.view.MotionEvent.ACTION_MOVE, x, y - step * 2.2f * i / 20, i * 10);
		touch(r2, android.view.MotionEvent.ACTION_UP, x, y - step * 2.2f, 300);
		after = order(a);
		System.out.println("DRAG up 2 places: " + after);
		b = before.split(" \\| ");
		c = after.split(" \\| ");
		check(c[2].equals(b[4]), "the card went up 2 places: " + after);
		// a cancel: the old place, nothing saved
		before = after;
		View r3 = rowAt(0);
		touch(r3, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
		for (int i = 1; i <= 10; i++) touch(r3, android.view.MotionEvent.ACTION_MOVE, x, y + step * 2.2f * i / 10, i * 10);
		touch(r3, android.view.MotionEvent.ACTION_CANCEL, x, y + step * 2.2f, 200);
		after = order(a);
		System.out.println("DRAG cancel: " + after);
		check(after.equals(before), "a cancelled drag keeps the order: " + after);
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/w");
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
		Fetcher.prefs(app).edit().putBoolean("dark", dark).putBoolean("farmer", true).putString("lang", lang).commit();
		TerrainLayer.auto = false;
		Lang.apply(app);
		Parcels.Parcel p = parcel(7, "Parcela 4", app);
		for (int i = 1; i <= 6; i++) parcel(100 + i, "Lot " + i, app);
		Fetcher.write(app, Parcels.dataFile(7), TodayShotTest.weatherJson());
		// a made up relief, falling towards the south-east
		ParcelData3.Terrain t = new ParcelData3.Terrain();
		t.w = 16;
		t.h = 16;
		t.lat0 = 44.202;
		t.lon0 = 27.298;
		t.dLat = -0.0002;
		t.dLon = 0.00027;
		t.cellM = 27;
		t.at = System.currentTimeMillis();
		t.key = TerrainLayer.key(p.corners);
		t.z = new float[256];
		t.inside = new boolean[256];
		t.low = new boolean[256];
		for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
			t.z[y * 16 + x] = 40 - x * 0.4f - y * 0.3f;
			t.inside[y * 16 + x] = x > 0 && x < 15 && y > 0 && y < 15;
			t.low[y * 16 + x] = x > 11 && y > 11 && x < 14 && y < 14;
		}
		t.slopeLo = 1;
		t.slopeMean = 2.1;
		t.slopeHi = 3;
		t.aspect = 135;
		t.lowHa = 0.3;
		t.lowZones = 1;
		Fetcher.write(app, ParcelData3.Terrain.file(7), t.text());

		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("open", "stats").putExtra("id", 7L).putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		Object stats = get(a, "stats");
		for (boolean l : new boolean[] { false, true }) {
			// a new start in each position: the test cannot turn its window under an open page
			ctl = start(ctl, l);
			stats = get(a, "stats");
			String o = l ? "-l" : "";
			for (int tab = 0; tab < 4; tab++) {
				set(stats, "tab", tab);
				call(a, "showStats", new Class<?>[] { long.class }, 7L);
				layout();
				scroll().scrollTo(0, 100000);
				shot("stats" + tab + "-end" + o);
			}
			set(stats, "tab", 0);
			set(stats, "hours", 24);
			call(a, "showStats", new Class<?>[] { long.class }, 7L);
			keeps("72 h", "spray72" + o);
			keeps("24 h", "spray24" + o);
			set(stats, "tab", 1);
			set(stats, "span", 7);
			call(a, "showStats", new Class<?>[] { long.class }, 7L);
			keeps(Tr.t("14 d", "14 z"), "rain14" + o);
			keeps(Tr.t("28 d", "28 z"), "rain28" + o);
			keeps(Tr.t("7 d", "7 z"), "rain7" + o);
		}
		ctl = start(ctl, false);
		stats = get(a, "stats");
		set(stats, "tab", 0);
		call(a, "showStats", new Class<?>[] { long.class }, 7L);
		layout();

		// the Terrain window, over the whole screen, and its tutorial
		CropUi ui = (CropUi) get(a, "crops");
		ui.terrain(Parcels.get(a, 7), (FrameLayout) root());
		layout();
		shot("terrain");
		scroll().scrollTo(0, 100000);
		shot("terrain-end");
		turn(true);
		layout();
		shot("terrain-l");
		turn(false);
		layout();
		Object pd3 = get(ui, "pd3");
		UiKit.Sheet sh = (UiKit.Sheet) get(pd3, "sheet");
		check(sh.full && sh.help != null, "the Terrain window has its tutorial");
		for (boolean l : new boolean[] { false, true }) {
			ctl = start(ctl, l);
			ui = (CropUi) get(a, "crops");
			ui.terrain(Parcels.get(a, 7), (FrameLayout) root());
			layout();
			sh = (UiKit.Sheet) get(get(ui, "pd3"), "sheet");
			sh.help.run();
			for (int step = 0; step < 4; step++) {
				for (int k = 0; k < 8; k++) {
					layout();
					ShadowLooper.idleMainLooper(120, java.util.concurrent.TimeUnit.MILLISECONDS);
				}
				shot("tour" + (step + 1) + (l ? "-l" : ""));
				View part = Tour.find(sh.scrim.getChildAt(0), new String[] { "tpic", "tlegend", "tfacts", "tlow" }[step]);
				int[] xy = new int[2];
				part.getLocationInWindow(xy);
				Object card = get(sh.tour, "card"), dim = get(sh.tour, "dimView");
				View cv = (View) card;
				System.out.println("SCROLL tour" + (step + 1) + (l ? "-l" : "") + " part y " + xy[1] + " h " + part.getHeight() + " sv " + scroll().getScrollY() + " card y " + cv.getTranslationY() + " h " + cv.getHeight() + " ring " + get(dim, "hole"));
				if (step < 3) tap(Tr.t("Next", "Înainte") + " ›");
			}
			a.onBackPressed();
			ShadowLooper.idleMainLooper();
			check(sh.open() && !sh.tour.active(), "Back ends only the tutorial");
		}
		a.onBackPressed();
		check(!sh.open(), "Back closes the Terrain window");
		ctl = start(ctl, false);
		ui = (CropUi) get(a, "crops");

		// the other windows of the parcel
		String[] names = { "irrigation", "measure", "note" };
		for (int i = 0; i < names.length; i++) {
			if (i == 0) ui.irrigation(Parcels.get(a, 7), null);
			else if (i == 1) ui.measurement(Parcels.get(a, 7), null);
			else ui.note(Parcels.get(a, 7), null);
			layout();
			shot("win-" + names[i]);
			scroll().scrollTo(0, 100000);
			shot("win-" + names[i] + "-end");
			turn(true);
			layout();
			shot("win-" + names[i] + "-l");
			turn(false);
			ui.closeSheet();
		}

		// every window with buttons: they float, the (?) above them
		for (boolean l : new boolean[] { false, true }) {
			ctl = start(ctl, l);
			ui = (CropUi) get(a, "crops");
			String o = l ? "-l" : "";
			String[] all = { "irrigation", "measure", "treatment", "note", "phase", "harvest", "lost", "which" };
			for (String n : all) {
				Parcels.Parcel x = Parcels.get(a, 7);
				if (n.equals("irrigation")) ui.irrigation(x, null);
				else if (n.equals("measure")) ui.measurement(x, null);
				else if (n.equals("treatment")) ui.treatment(x, null);
				else if (n.equals("note")) ui.note(x, null);
				else if (n.equals("phase")) ui.phase(x, 0);
				else if (n.equals("harvest")) ui.harvest(x, 0);
				else if (n.equals("lost")) ui.lost(x, 0);
				else {
					ParcelCopy.showPick(a, (UiKit) get(ui, "k"), (FrameLayout) root(), null);
				}
				layout();
				UiKit.Sheet w = (UiKit.Sheet) (n.equals("which") ? staticOf(ParcelCopy.class, "sheet") : get(ui, "sheet"));
				check(w != null && w.open(), n + " is open"); // v3.032.03: whole only when the content needs it
				narrow(n + o, w.scrim);
				shot("btn-" + n + o);
				over(n + o, w);
				shot("btn-" + n + "-end" + o);
				if (n.equals("which")) ((FrameLayout) root()).removeView(w.scrim);
				else ui.closeSheet();
			}
		}
		ctl = start(ctl, false);
		ui = (CropUi) get(a, "crops");

		// the copy window, the import from a copy, the history: no button as wide as the window
		for (boolean l : new boolean[] { false, true }) {
			ctl = start(ctl, l);
			ui = (CropUi) get(a, "crops");
			String o = l ? "-l" : "";
			Class<?> host = Class.forName("ro.meteoalarm.android.ParcelCopy$Host");
			Object none = java.lang.reflect.Proxy.newProxyInstance(host.getClassLoader(), new Class<?>[] { host }, new java.lang.reflect.InvocationHandler() {
				public Object invoke(Object x, Method m, Object[] v) {
					return null;
				}
			});
			java.io.File dir = (java.io.File) callStatic(ParcelCopy.class, "dir", a);
			dir.mkdirs();
			java.nio.file.Files.write(new java.io.File(dir, "MeteoAlarm-parcele-20261229-1200.json").toPath(), Backup.export(a).getBytes("UTF-8"));
			// v3.030.04: the copies the farmer saved (kept by address) show in "Your copies"
			for (String sn : new String[] { "Date parcele - 30.12.2026.json", "Date parcele - 14.12.2026.json" }) {
				java.io.File sf = new java.io.File(dir, sn);
				java.nio.file.Files.write(sf.toPath(), Backup.export(a).getBytes("UTF-8"));
				ParcelCopy.remember(a, android.net.Uri.fromFile(sf), sn, 7);
			}
			if (!l) folderCopies();
			for (String n : new String[] { "copy", "restore", "history", "seasons", "terrain" }) {
				if (n.equals("history")) ui.history(Parcels.get(a, 7));
				else if (n.equals("seasons")) ui.seasons(Parcels.get(a, 7), new ArrayList<Integer>());
				else if (n.equals("terrain")) ui.terrain(Parcels.get(a, 7), (FrameLayout) root());
				else callStatic(ParcelCopy.class, n.equals("copy") ? "show" : "showRestore", a, get(ui, "k"), root(), none);
				if (n.equals("restore")) waitFolder();
				layout();
				boolean mine = !n.equals("copy") && !n.equals("restore");
				UiKit.Sheet w = (UiKit.Sheet) (n.equals("terrain") ? get(get(ui, "pd3"), "sheet") : mine ? get(ui, "sheet") : staticOf(ParcelCopy.class, "sheet"));
				check(w != null && w.open(), n + " is open"); // v3.032.03: whole only when the content needs it
				narrow(n + o, w.scrim);
				shot("all-" + n + o);
				ScrollView sv = (ScrollView) get(w, "scroll");
				sv.scrollTo(0, 100000);
				shot("all-" + n + "-end" + o);
				if (mine) ui.closeSheet();
				else ((FrameLayout) root()).removeView(w.scrim);
			}
		}
		ctl = start(ctl, false);
		ui = (CropUi) get(a, "crops");

		// "Parcel data" and the lower place of the map: whole windows too, Save clear of the (?)
		Method low = FarmActivity.class.getDeclaredMethod("terrainDetails", TerrainLayer.Item.class);
		low.setAccessible(true);
		Parcels.Parcel pp = Parcels.get(a, 7);
		for (boolean l : new boolean[] { false, true }) {
			ctl = start(ctl, l);
			ui = (CropUi) get(a, "crops");
			String o = l ? "-l" : "";
			ui.parcelData(Parcels.get(a, 7), (FrameLayout) root());
			layout();
			UiKit.Sheet w = (UiKit.Sheet) get(get(ui, "pd3"), "sheet");
			check(w.full, "Parcel data is a whole window");
			narrow("data" + o, w.scrim);
			shot("win-data" + o);
			scroll().scrollTo(0, 100000);
			shot("win-data-end" + o);
			over("data" + o, w);
			TextView save = find(root(), Tr.t("Save", "Salvează"));
			View q = (View) get(w, "about");
			int[] sa = new int[2], qa = new int[2];
			save.getLocationInWindow(sa);
			q.getLocationInWindow(qa);
			check(save.getLineCount() == 1, "Save stays on one line");
			check(sa[0] + save.getWidth() <= qa[0] || sa[0] >= qa[0] + q.getWidth() || sa[1] >= qa[1] + q.getHeight() || qa[1] >= sa[1] + save.getHeight(), "Save is clear of the (?)");
			ui.closeSheet();
			low.invoke(a, TerrainLayer.item(a, 7, pp.name, pp.corners));
			layout();
			shot("win-low" + o);
			a.onBackPressed();
			ShadowLooper.idleMainLooper();

			java.io.File f = new java.io.File(a.getCacheDir(), "copy.json");
			java.nio.file.Files.write(f.toPath(), Backup.export(a).getBytes("UTF-8"));
			Method porter = FarmActivity.class.getDeclaredMethod("porter");
			porter.setAccessible(true);
			Method open = DataPorter.class.getDeclaredMethod("openData", android.net.Uri.class);
			open.setAccessible(true);
			open.invoke(porter.invoke(a), android.net.Uri.fromFile(f));
			ShadowLooper.idleMainLooper();
			android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
			View dv = d.getWindow().getDecorView();
			int sw = land ? lw : pw, sh2 = land ? lh : ph;
			CropShotTest.shot(dv, sw, sh2, dark, out + "-win-import" + o + ".png");
			List<ScrollView> svs = new ArrayList<ScrollView>();
			all(dv, ScrollView.class, svs);
			svs.get(0).scrollTo(0, 100000);
			CropShotTest.shot(dv, sw, sh2, dark, out + "-win-import-end" + o + ".png");
			List<HelpButton> hb = new ArrayList<HelpButton>();
			all(dv, HelpButton.class, hb);
			check(hb.size() == 1, "one (?) in the import window");
			int[] ha = new int[2], ra = new int[2];
			hb.get(0).getLocationInWindow(ha);
			for (String label : new String[] { Tr.t("Add", "Adaugă"), Tr.t("Replace", "Înlocuiește") }) {
				TextView b = find(dv, label);
				b.getLocationInWindow(ra);
				check(b.getHeight() > 0 && (ra[0] + b.getWidth() <= ha[0] || ra[0] >= ha[0] + hb.get(0).getWidth() || ra[1] >= ha[1] + hb.get(0).getHeight() || ha[1] >= ra[1] + b.getHeight()), label + " is clear of the (?)");
			}
			if (!l) {
				svs.get(0).scrollTo(0, 100000);
				View words = svs.get(0).getChildAt(0);
				int[] wa = new int[2], ta = new int[2];
				words.getLocationInWindow(wa);
				find(dv, Tr.t("Add", "Adaugă")).getLocationInWindow(ta);
				hb.get(0).getLocationInWindow(ha);
				int room = words.getPaddingBottom();
				System.out.println("END import content " + (wa[1] + words.getHeight()) + " (?) " + ha[1] + " buttons " + ta[1]);
				check(wa[1] + words.getHeight() - room <= ta[1] + 1, "the last row of Import stands over the buttons");
				List<View> every = new ArrayList<View>();
				all(words, View.class, every);
				float dq = a.getResources().getDisplayMetrics().density;
				int qx = ha[0] + hb.get(0).getWidth() - Math.round(38 * dq), qy = ha[1] + Math.round(14 * dq), qh = Math.round(29 * dq);
				int[] va = new int[2];
				for (View v : every) if (!(v instanceof ViewGroup) && v.getClass() != View.class && !(v instanceof TextView) && v.isShown()) {
					v.getLocationInWindow(va);
					check(va[0] + v.getWidth() <= qx || va[1] + v.getHeight() <= qy || va[1] >= qy + qh, "a switch of Import is under the (?)");
				}
				check(ha[1] + hb.get(0).getHeight() <= ta[1] + 1, "the (?) stands over Add and Replace");
			}
			for (String label : new String[] { Tr.t("Add", "Adaugă"), Tr.t("Replace", "Înlocuiește") }) {
				TextView b = find(dv, label);
				check(b.getWidth() <= b.getPaint().measureText(label) + b.getPaddingLeft() + b.getPaddingRight() + 6, label + " is as wide as its words, " + b.getWidth());
			}
			if (l) {
				int[] left = new int[2];
				svs.get(0).getLocationInWindow(left);
				hb.get(0).getLocationInWindow(ha);
				check(ha[0] >= left[0] + svs.get(0).getWidth(), "sideways the (?) is beside the list, over nothing");
			}
			d.dismiss();
		}
		ctl = start(ctl, false);
		ui = (CropUi) get(a, "crops");

		// Farmer 3.0 opens the same windows: they keep their own look there
		Object was = get(a, "screen");
		set(a, "screen", "farm3");
		ui.note(Parcels.get(a, 7), null);
		check(!((UiKit.Sheet) get(ui, "sheet")).full, "in Farmer 3.0 the window stays as before");
		ui.closeSheet();
		ui.parcelData(Parcels.get(a, 7), (FrameLayout) root());
		check(!((UiKit.Sheet) get(get(ui, "pd3"), "sheet")).full, "3.0: Parcel data as before");
		ui.closeSheet();
		ui.terrain(Parcels.get(a, 7), (FrameLayout) root());
		check(!((UiKit.Sheet) get(get(ui, "pd3"), "sheet")).full, "3.0: Terrain as before");
		ui.closeSheet();
		set(a, "screen", was);

		// ticking parcels: the buttons float over the list
		call(a, "showList", new Class<?>[] {});
		Method pl = null;
		ctl.pause().stop().destroy();
		ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		if (!"plist".equals(get(a, "screen"))) call(a, "home", new Class<?>[] {});
		for (int n : new int[] { 7, 2 }) {
			if (n == 2) for (int i = 2; i <= 6; i++) Parcels.delete(a, 100 + i);
			for (boolean l : new boolean[] { false, true }) {
				turn(l);
				Object list = get(a, "plist");
				set(list, "select", true);
				call(list, "show", new Class<?>[] {});
				layout();
				String o = "-" + n + (l ? "-l" : "");
				shot("select" + o);
				{ // one parcel ticked: Edit and Delete are on
					Object pl2 = plist();
					java.util.Set<Long> tk = (java.util.Set<Long>) get(pl2, "ticked");
					ScrollView lsv = (ScrollView) get(pl2, "listSv");
					lsv.scrollTo(0, 150);
					int y0 = lsv.getScrollY();
					int range0 = lsv.getChildAt(0).getHeight() - lsv.getHeight();
					tk.add(Parcels.sorted(a).get(0).id);
					Method sh2 = pl2.getClass().getDeclaredMethod("show");
					sh2.setAccessible(true);
					sh2.invoke(pl2);
					layout();
					ScrollView lsv2 = (ScrollView) get(pl2, "listSv");
					lsv2.getViewTreeObserver().dispatchOnGlobalLayout(); // what the phone does after each layout pass
					ShadowLooper.idleMainLooper();
					System.out.println("DRAG tick scroll " + (l ? "land " : "port ") + y0 + " -> " + lsv2.getScrollY() + " range " + (lsv2.getChildAt(0).getHeight() - lsv2.getHeight()) + " old range " + range0 + " same view " + (lsv == lsv2));
					check(y0 == 0 || lsv2.getScrollY() == y0, "ticking a parcel keeps the scroll position: " + y0 + " -> " + lsv2.getScrollY());
					shot("select-ticked-" + n + o);
					tk.clear();
					sh2.invoke(pl2);
					layout();
				}
				if (n == 7 && !l) { dragCheck(); backWhileDragging(); edgeScroll(); driveIntent(); panels(); selKept(); taskRoot(); keepOpen(); settingsBox(); switchStay(); pagesStay(); probeCheck(); autoCopy(); }
				if (n == 7 && l) { dragCols(); edgeCols(); switchStay(); }
				lift(o);
				ScrollView s = scroll();
				s.scrollTo(0, 100000);
				shot("select-end" + o);
				s.scrollTo(0, 100000); // the picture lays the page out again at another size, which drops a short scroll
				TownsShotTest.noNote(root(), Tr.t("Tap a parcel to tick it.", "Atinge o parcelă ca s-o bifezi."), "select" + o); // v3.032.03: no note while ticking
			}
		}
		turn(false);
		System.out.println("OK windows");
	}
}
