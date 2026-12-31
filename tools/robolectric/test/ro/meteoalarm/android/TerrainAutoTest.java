package ro.meteoalarm.android;

import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;
import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * v3.023.03 (Viorel 28.12): the parcel's relief comes by itself. Real downloads; "no internet" is a proxy port that
 * answers nothing. Without internet at all the test fails at its first step.
 */
@RunWith(RobolectricTestRunner.class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = 33, manifest = Config.NONE)
public class TerrainAutoTest {
	private android.app.Activity app;
	private String port;
	private int bad;

	private void check(boolean ok, String what) {
		System.out.println((ok ? "DBG ok   " : "DBG FAIL ") + what);
		if (!ok) bad++;
	}

	private void offline(boolean off) {
		System.setProperty("https.proxyPort", off ? "1" : port);
	}

	private interface Until {
		boolean done();
	}

	/** Runs the main looper while the download threads work, at most SECONDS. */
	private boolean waitFor(int seconds, Until u) throws Exception {
		for (int i = 0; i < seconds * 10; i++) {
			ShadowLooper.idleMainLooper();
			if (u.done()) return true;
			Thread.sleep(100);
		}
		return false;
	}

	private File file(long id) {
		return new File(app.getFilesDir(), ParcelData3.Terrain.file(id));
	}

	private void forget(long... ids) {
		for (long id : ids) file(id).delete();
	}

	private static Object call(Object o, String f, Class<?>[] c, Object... v) throws Exception {
		Method m = o.getClass().getDeclaredMethod(f, c);
		m.setAccessible(true);
		return m.invoke(o, v);
	}

	private static void texts(View v, List<String> to) {
		if (v.getVisibility() != View.VISIBLE) return;
		if (v instanceof TextView) to.add(((TextView) v).getText().toString());
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) texts(((ViewGroup) v).getChildAt(i), to);
	}

	private static String all(android.app.Activity a) {
		List<String> l = new ArrayList<String>();
		texts(a.findViewById(android.R.id.content), l);
		return l.toString();
	}

	@Test
	public void run() throws Exception {
		port = System.getProperty("https.proxyPort", "");
		android.content.res.AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = android.content.res.AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		RuntimeEnvironment.setQualifiers("ro-rRO-port-xxhdpi");
		Locale.setDefault(new Locale("ro", "RO"));
		app = Robolectric.buildActivity(android.app.Activity.class).setup().get();
		Fetcher.prefs(app).edit().putBoolean("farmer", true).putString("lang", "ro").commit();
		Lang.apply(app);
		TerrainLayer.auto = false;
		Demo3.set(app, true);
		Demo3.reset(app);
		TerrainLayer.auto = true;
		final Parcels.Parcel a = Parcels.get(app, 880001), b = Parcels.get(app, 880002), c = Parcels.get(app, 880003);
		forget(a.id, b.id, c.id);

		// 1. a parcel that always fails (far too large), first in the queue, does not stop the others
		Parcels.Parcel huge = new Parcels.Parcel();
		huge.id = 99;
		huge.name = "uriasa";
		huge.corners = new double[] { 44.0, 26.0, 44.6, 26.0, 44.6, 26.9, 44.0, 26.9 };
		TerrainLayer.sync(app, Arrays.asList(huge, a, b), null);
		check(waitFor(60, new Until() {
			public boolean done() {
				return TerrainLayer.ready(app, a) && TerrainLayer.ready(app, b);
			}
		}), "a bad parcel first: the two good ones after it are downloaded");

		// 2. what is saved is not downloaded again; a file from before v3.012 (no key) stays too
		long at = file(a.id).lastModified();
		Thread.sleep(1100);
		TerrainLayer.sync(app, Arrays.asList(a, b), null);
		waitFor(2, new Until() {
			public boolean done() {
				return false;
			}
		});
		check(file(a.id).lastModified() == at, "saved terrain is not downloaded again");
		String text = Fetcher.read(app, ParcelData3.Terrain.file(a.id));
		String head = text.substring(0, text.indexOf('\n'));
		Fetcher.write(app, ParcelData3.Terrain.file(a.id), head.substring(0, head.lastIndexOf(' ')) + text.substring(text.indexOf('\n')));
		check(TerrainLayer.ready(app, a), "an old terrain file (before v3.012) counts as there");

		// 3. without internet nothing comes; when it is back, the queued parcel comes by itself (the 60 s retry)
		offline(true);
		for (File f : new File(app.getFilesDir().getPath()).listFiles()) if (f.getName().startsWith("relief") || f.isDirectory() && f.getName().contains("relief")) delete(f);
		delete(new File(app.getCacheDir(), "relief"));
		forget(c.id);
		final int[] failed = { 0 };
		TerrainLayer.need(app, c, null, new Runnable() {
			public void run() {
				failed[0]++;
			}
		});
		boolean off = waitFor(30, new Until() {
			public boolean done() {
				return failed[0] > 0;
			}
		});
		boolean cached = TerrainLayer.ready(app, c);
		check(off || cached, "without internet: told once" + (cached ? " (the map tiles were already saved, so it is worked out offline)" : ""));
		offline(false);
		ShadowLooper.idleMainLooper(61, java.util.concurrent.TimeUnit.SECONDS);
		check(waitFor(60, new Until() {
			public boolean done() {
				return TerrainLayer.ready(app, c);
			}
		}), "internet back: the parcel comes by itself");

		// 4. the app's start: after 3 s, off the screen's thread, the missing ones come
		forget(a.id, b.id, c.id);
		long t0 = System.nanoTime();
		TerrainLayer.start(app);
		check((System.nanoTime() - t0) / 1000000 < 50, "start() returns at once");
		ShadowLooper.idleMainLooper(4, java.util.concurrent.TimeUnit.SECONDS);
		check(waitFor(60, new Until() {
			public boolean done() {
				return TerrainLayer.ready(app, a) && TerrainLayer.ready(app, b) && TerrainLayer.ready(app, c);
			}
		}), "at the app's start every parcel gets its terrain");

		// 5. straight into Statistics, in Fermier 2.0 and 3.0
		for (boolean three : new boolean[] { false, true }) {
			Demo3.set(app, three);
			if (!three) {
				// a parcel of the farmer's own (the examples are only Fermier 3.0's)
				Parcels.Parcel own = new Parcels.Parcel();
				own.id = 5;
				own.name = "a mea";
				own.corners = a.corners;
				own.lat = a.lat;
				own.lon = a.lon;
				Fetcher.prefs(app).edit().putString("parcels", own.line() + "\n").commit();
			}
			final Parcels.Parcel p = Parcels.get(app, three ? 880001 : 5);
			if (p == null) {
				check(false, "no example parcel with Fermier " + (three ? "3.0" : "2.0"));
				continue;
			}
			forget(p.id);
			ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("open", "stats").putExtra("id", p.id));
			ctl.setup();
			check(waitFor(60, new Until() {
				public boolean done() {
					return TerrainLayer.ready(app, p);
				}
			}), "straight into Statistics (Fermier " + (three ? "3.0" : "2.0") + "): the terrain comes");
			final FarmActivity f = ctl.get();

			// 6. the PDF right after the terrain is missing: it waits, then saves
			forget(p.id);
			android.app.AlertDialog before = ShadowAlertDialog.getLatestAlertDialog();
			call(f, "exportStats", new Class<?>[] { Parcels.Parcel.class, int.class }, p, 0);
			final android.app.AlertDialog d = ShadowAlertDialog.getLatestAlertDialog();
			check(d != null && d != before && d.isShowing(), "PDF without terrain: the wait window shows");
			check(d != null && waitFor(60, new Until() {
				public boolean done() {
					return !d.isShowing();
				}
			}) && TerrainLayer.ready(app, p), "PDF: saved after the terrain came");

			// 7. the Terrain window asks nothing and fills by itself
			forget(p.id);
			android.widget.FrameLayout root = (android.widget.FrameLayout) get(f, "root");
			ParcelData3 pd = new ParcelData3(f, (UiKit) call(f, "kit", new Class<?>[0]));
			before = ShadowAlertDialog.getLatestAlertDialog();
			call(pd, "terrain", new Class<?>[] { Parcels.Parcel.class, android.widget.FrameLayout.class }, p, root);
			ShadowLooper.idleMainLooper();
			check(ShadowAlertDialog.getLatestAlertDialog() == before && (all(f).contains("Se descarc") || all(f).contains("Desc?rcat:") || all(f).contains("Desc\u0103rcat:")), "Terrain window: no question, it says it downloads");
			check(waitFor(60, new Until() {
				public boolean done() {
					return all(f).contains("Coboară spre");
				}
			}), "Terrain window: fills by itself");
			call(pd, "closeSheet", new Class<?>[0]);

			// 8. Parcel data: no button to press
			forget(p.id);
			call(pd, "data", new Class<?>[] { Parcels.Parcel.class, android.widget.FrameLayout.class }, p, root);
			ShadowLooper.idleMainLooper();
			check(!all(f).contains("Descarcă terenul"), "Parcel data: no download button");
			check(waitFor(60, new Until() {
				public boolean done() {
					return all(f).contains("Teren descărcat");
				}
			}), "Parcel data: the line changes by itself");
			// 9. v3.024: the Terrain button of the outline's box opens the window; Back closes only the window
			call(pd, "closeSheet", new Class<?>[0]);
			call(f, "showPlot", new Class<?>[] { Parcels.Parcel.class, int.class }, p, 0);
			ShadowLooper.idleMainLooper();
			android.widget.TextView chip = find(f.findViewById(android.R.id.content), "Terenul");
			check(chip != null, "outline's box: the Terrain button");
			if (chip != null) {
				chip.performClick();
				check(waitFor(60, new Until() {
					public boolean done() {
						return all(f).contains("Coboară spre");
					}
				}), "the button opens the Terrain window");
				f.onBackPressed();
				ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
				check("plot".equals(get(f, "screen")) && !all(f).contains("Coboară spre"), "Back closes the window, the outline stays");
			}
			// 10. v3.025: the Terrain button of the map card opens the window; Back closes only the window
			java.lang.reflect.Field open = f.getClass().getDeclaredField("listOpen");
			open.setAccessible(true);
			open.set(f, p.id);
			call(f, "showList", new Class<?>[0]);
			ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
			View mountain = described(f.findViewById(android.R.id.content), "Terenul: " + p.name);
			check(mountain != null, "map card: the Terrain button");
			if (mountain != null) {
				mountain.performClick();
				check(waitFor(60, new Until() {
					public boolean done() {
						return all(f).contains("Coboară spre");
					}
				}), "the map card's button opens the Terrain window");
				f.onBackPressed();
				ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
				check("list".equals(get(f, "screen")) && !all(f).contains("Coboară spre"), "Back closes the window, the map stays");
			}
			ctl.pause().stop().destroy();
		}
		if (bad > 0) throw new AssertionError(bad + " problems");
		System.out.println("OK terrain");
	}

	private static android.widget.TextView find(View v, String text) {
		if (v instanceof android.widget.TextView && text.contentEquals(((android.widget.TextView) v).getText())) return (android.widget.TextView) v;
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
			android.widget.TextView t = find(((ViewGroup) v).getChildAt(i), text);
			if (t != null) return t;
		}
		return null;
	}

	private static View described(View v, String d) {
		if (d.contentEquals(String.valueOf(v.getContentDescription()))) return v;
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
			View x = described(((ViewGroup) v).getChildAt(i), d);
			if (x != null) return x;
		}
		return null;
	}

	private static void delete(File f) {
		File[] l = f.listFiles();
		if (l != null) for (File x : l) delete(x);
		f.delete();
	}

	private static Object get(Object o, String f) throws Exception {
		java.lang.reflect.Field x = o.getClass().getDeclaredField(f);
		x.setAccessible(true);
		return x.get(o);
	}
}
