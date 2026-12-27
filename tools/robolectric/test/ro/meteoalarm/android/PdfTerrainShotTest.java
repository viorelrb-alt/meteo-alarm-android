package ro.meteoalarm.android;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.lang.reflect.Method;
import java.util.Locale;
import ro.meteoalarm.android.core.Tr;

/** v3.014: the "Terenul parcelei" block of the parcel's PDF, drawn on a bitmap page. -Dout -Dlang */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class PdfTerrainShotTest {
	private static ParcelData3.Terrain fake(Parcels.Parcel p) {
		ParcelData3.Terrain t = new ParcelData3.Terrain();
		t.w = 30;
		t.h = 24;
		double mx = -90, mn = 180, ml = 180;
		for (int i = 0; i < p.corners.length / 2; i++) {
			mx = Math.max(mx, p.corners[2 * i]);
			mn = Math.min(mn, p.corners[2 * i]);
			ml = Math.min(ml, p.corners[2 * i + 1]);
		}
		t.dLat = (mx - mn) / 16;
		t.dLon = t.dLat * 1.4;
		t.lat0 = mx + 4 * t.dLat;
		t.lon0 = ml - 4 * t.dLon;
		t.cellM = 27;
		t.tiles = 4;
		t.bytes = 180000;
		t.at = System.currentTimeMillis();
		t.z = new float[t.w * t.h];
		t.low = new boolean[t.w * t.h];
		t.inside = new boolean[t.w * t.h];
		// v3.011: the hollow lies INSIDE the parcel (cells of the polygon), the same code as the real download decides the rest
		double[] c = p.corners;
		try {
			Method ip = ParcelData3.Terrain.class.getDeclaredMethod("inPoly", double[].class, double.class, double.class);
			ip.setAccessible(true);
			int sx = 0, sy = 0, n = 0;
			for (int y = 0; y < t.h; y++)
				for (int x = 0; x < t.w; x++) {
					double la = t.lat0 - (y + 0.5) * t.dLat, lo = t.lon0 + (x + 0.5) * t.dLon;
					t.inside[y * t.w + x] = (Boolean) ip.invoke(null, c, la, lo);
					if (t.inside[y * t.w + x]) {
						sx += x;
						sy += y;
						n++;
					}
				}
			int cx = n > 0 ? sx / n : 0, cy = n > 0 ? sy / n : 0;
			for (int y = 0; y < t.h; y++)
				for (int x = 0; x < t.w; x++) {
					float z = 40f + x * 0.12f + y * 0.05f;
					if (Math.abs(x - cx) <= 1 && Math.abs(y - cy) <= 1) z -= 2f;
					t.z[y * t.w + x] = z;
				}
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		t.analyse();
		return t;
	}


	@Test
	public void run() throws Exception {
		android.content.res.AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = android.content.res.AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		String lang = System.getProperty("lang", "ro");
		RuntimeEnvironment.setQualifiers("ro-rRO-port-xxhdpi");
		Locale.setDefault(new Locale("ro", "RO"));
		Activity app = Robolectric.buildActivity(Activity.class).setup().get();
		Fetcher.prefs(app).edit().putBoolean("farmer", true).putString("lang", lang).commit();
		Lang.apply(app);
		TerrainLayer.auto = false;
		Demo3.set(app, true);
		Demo3.reset(app);
		Parcels.Parcel p = Parcels.get(app, 880003);
		check(!PdfTerrain.has(app, p), "no terrain yet: no block");
		Fetcher.write(app, ParcelData3.Terrain.file(880003), fake(p).text());
		check(PdfTerrain.has(app, p), "terrain: block");
		Bitmap bmp = Bitmap.createBitmap(595 * 2, 400 * 2, Bitmap.Config.ARGB_8888);
		Canvas c = new Canvas(bmp);
		c.scale(2, 2);
		c.drawColor(0xFFFFFFFF);
		Paint t = new Paint(Paint.ANTI_ALIAS_FLAG), b = new Paint(Paint.ANTI_ALIAS_FLAG), l = new Paint(Paint.ANTI_ALIAS_FLAG);
		t.setColor(0xFF000000);
		b.setColor(0xFF000000);
		b.setTypeface(Fonts.bold(app));
		t.setTypeface(Fonts.reg(app));
		l.setColor(0xFF999999);
		l.setStrokeWidth(0.6f);
		float h = PdfTerrain.draw(app, p, c, 40, 20, 515, t, b, l);
		System.out.println("DBG height " + h);
		check(h > 200 && h < 360, "height " + h);
		java.io.FileOutputStream o = new java.io.FileOutputStream(System.getProperty("out", "/tmp/pdf") + "-terrain.png");
		bmp.compress(Bitmap.CompressFormat.PNG, 100, o);
		o.close();
		// the same drawn gray, as a printer would (black and white)
		Bitmap g = Bitmap.createBitmap(bmp.getWidth(), bmp.getHeight(), Bitmap.Config.ARGB_8888);
		for (int x = 0; x < g.getWidth(); x++)
			for (int y = 0; y < g.getHeight(); y++) {
				int px = bmp.getPixel(x, y);
				int v = (int) (0.299 * ((px >> 16) & 255) + 0.587 * ((px >> 8) & 255) + 0.114 * (px & 255));
				g.setPixel(x, y, 0xFF000000 | v << 16 | v << 8 | v);
			}
		o = new java.io.FileOutputStream(System.getProperty("out", "/tmp/pdf") + "-terrain-bw.png");
		g.compress(Bitmap.CompressFormat.PNG, 100, o);
		o.close();
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}
}
