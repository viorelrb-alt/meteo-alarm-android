package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Trail;
import ro.meteoalarm.android.core.TrailReturn;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** v2.340: draws the emergency navigation window and the trail screens (NavPanel) on a PC. Not part of the app. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class NavShotTest {
	static void set(Object o, String f, Object v) throws Exception {
		Class<?> k = o instanceof Class ? (Class<?>) o : o.getClass();
		Field x = k.getDeclaredField(f);
		x.setAccessible(true);
		x.set(o instanceof Class ? null : o, v);
	}

	static void shot(View v, int w, int h, String out) throws Exception {
		v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
		v.layout(0, 0, w, h);
		Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
		Canvas c = new Canvas(b);
		c.drawColor(0xFFDDE3EE);
		v.draw(c);
		FileOutputStream f = new FileOutputStream(out);
		b.compress(Bitmap.CompressFormat.PNG, 100, f);
		f.close();
	}

	@Test
	public void run() throws Exception {
		String apk = System.getProperty("apk");
		Activity a = Robolectric.buildActivity(Activity.class).setup().get();
		Context ctx = a;
		AssetManager am = ctx.getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, apk);
		// v2.344: -Dlang=en draws the windows in English (the picture of "Send the app").
		if ("en".equals(System.getProperty("lang"))) ro.meteoalarm.android.core.Tr.set("en", null);
		String out = System.getProperty("out", "/tmp/nav");
		new File(out).getParentFile().mkdirs();
		java.io.InputStream in = am.open("cities.txt");
		java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
		byte[] buf = new byte[8192];
		int n;
		while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
		Cities cities = new Cities(bo.toString("UTF-8"));
		Typeface reg = Typeface.createFromAsset(am, "fonts/LiberationSans-Regular.ttf"), bold = Typeface.createFromAsset(am, "fonts/LiberationSans-Bold.ttf");
		String[] cfg = System.getProperty("cfg", "1080x2340x2.75x1x0").split(",");
		String[] only = System.getProperty("screens", "pos,nav,trail,ret-ok,ret-verify,ret-dev,stop").split(",");
		double la0 = 44.2030, lo0 = 27.3250;
		String tilesDir = System.getProperty("tiles");
		if (tilesDir != null) {
			la0 = Double.parseDouble(System.getProperty("la", "45.36"));
			lo0 = Double.parseDouble(System.getProperty("lo", "22.90"));
			File rd = new File(ctx.getFilesDir(), "relief");
			rd.mkdirs();
			for (File f : new File(tilesDir).listFiles()) java.nio.file.Files.copy(f.toPath(), new File(rd, f.getName()).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		}
		if (System.getProperty("streets") != null) {
			File od = new File(ctx.getFilesDir(), "offmaps");
			od.mkdirs();
			java.nio.file.Files.copy(new File(System.getProperty("streets")).toPath(), new File(od, "s-ro-calarasi.map").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		}
		if (System.getProperty("bld") != null) {
			File bd = new File(ctx.getFilesDir(), "bld");
			bd.mkdirs();
			java.nio.file.Files.copy(new File(System.getProperty("bld")).toPath(), new File(bd, "ro-calarasi-calarasi.bld").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		}
		for (String cf : cfg) {
			String[] q = cf.split("x");
			int w = Integer.parseInt(q[0]), h = Integer.parseInt(q[1]);
			float dens = Float.parseFloat(q[2]), ts = Float.parseFloat(q[3]);
			boolean dark = q[4].equals("1");
			RuntimeEnvironment.setQualifiers("w" + (int) (w / dens) + "dp-h" + (int) (h / dens) + "dp-" + (w > h ? "land" : "port") + "-xxhdpi");
			ctx.getResources().getDisplayMetrics().widthPixels = w;
			ctx.getResources().getDisplayMetrics().heightPixels = h;
			TextSize.set(ctx, ts, false);
			for (String sc : only) {
				// a trail: 12 points 800 m apart going north-east, one every 10 minutes
				Fetcher.prefs(ctx).edit().clear().apply();
				TextSize.set(ctx, ts, false);
				Nav.trail = null;
				Nav.ret = null;
				Trail t = Nav.newTrail(ctx);
				long now = System.currentTimeMillis() - 12 * 600000L - 120000L;
				for (int i = 0; i < Integer.getInteger("pts", 12); i++) t.offer(la0 - 0.0075 + i * 0.0006, lo0 - 0.012 + i * 0.0011, 12f, now + i * 600000L);
				set(NavService.class, "on", false);
				NavPanel p = new NavPanel(ctx, reg, bold);
				NavPanel.sheetMin = "1".equals(System.getenv("SHEETMIN"));
				if (Boolean.getBoolean("on")) Nav.setOn(ctx, true);
				p.showMap(cities, la0, lo0, 0f, dark, false, "Călărași");
				if (System.getProperty("streets") != null) {
					for (int k = 0; k < 100 && (Nav.working || !Nav.ready); k++) Thread.sleep(100);
					System.out.println("WAYS " + Nav.ways.size() + " ready " + Nav.ready);
				}
				if (Boolean.getBoolean("take")) {
					// the first GPS fix of the phone arrives a few seconds after the window opens
					android.location.Location fx = new android.location.Location("gps");
					fx.setLatitude(la0);
					fx.setLongitude(lo0);
					fx.setAccuracy(41f);
					fx.setTime(System.currentTimeMillis());
					Method tk = NavPanel.class.getDeclaredMethod("take", android.location.Location.class);
					tk.setAccessible(true);
					tk.invoke(p, fx);
					for (int k = 0; k < 40 && Nav.working; k++) Thread.sleep(100);
					org.robolectric.shadows.ShadowLooper.idleMainLooper();
				}
				if (sc.equals("pos") || sc.equals("race")) {
					set(p, "scr", 0);
					if (sc.equals("race")) {
						// v2.343: the roads arrive from another thread while the relief is being drawn (the stop of 25.12 16:06)
						final java.util.List<ro.meteoalarm.android.core.NavRoute.Way> real = Nav.ways;
						if (real.isEmpty()) throw new IllegalStateException("race needs -Dstreets");
						Nav.ways = new java.util.ArrayList<ro.meteoalarm.android.core.NavRoute.Way>();
						NavPanel.midDraw = new Runnable() {
							public void run() {
								Nav.ways = real;
								NavPanel.midDraw = null;
							}
						};
					}
				} else if (sc.equals("nav")) {
					set(NavService.class, "on", true);
					Nav.setOn(ctx, true);
					set(p, "ordinary", false);
				} else if (sc.equals("trail")) {
					set(NavService.class, "on", true);
					Nav.setOn(ctx, true);
					Method o = NavPanel.class.getDeclaredMethod("openTrail", boolean.class);
					o.setAccessible(true);
					o.invoke(p, false);
				} else if (sc.startsWith("ret")) {
					set(NavService.class, "on", true);
					Nav.setOn(ctx, true);
					Nav.returnTo(ctx, 3, la0, lo0);
					TrailReturn r = Nav.ret;
					r.state = sc.equals("ret-ok") ? TrailReturn.OK : sc.equals("ret-verify") ? TrailReturn.VERIFY : TrailReturn.DEVIATED;
					r.passed = 7;
					set(p, "ordinary", true);
					set(p, "scr", 2);
				} else if (sc.equals("stop")) {
					set(NavService.class, "on", false);
					Nav.setOn(ctx, true);
					set(p, "ordinary", true);
					set(p, "scr", 3);
				}
				shot(p, w, h, out + "-" + sc + "-" + w + "x" + h + "-t" + ts + (dark ? "-dark" : "-light") + ".png");
			}
		}
	}
}
