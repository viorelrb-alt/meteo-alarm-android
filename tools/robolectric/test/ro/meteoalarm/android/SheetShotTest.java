package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.FrameLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import java.io.FileOutputStream;
import java.lang.reflect.Method;

/** The "Ce e nou" and "Despre" window (BottomSheet): -Dnews=true draws the change log, else About; same -D options as ShotTest. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class SheetShotTest {
	@Test
	public void run() throws Exception {
		String apk = System.getProperty("apk");
		Activity a = Robolectric.buildActivity(Activity.class).setup().get();
		Context ctx = a;
		AssetManager am = ctx.getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, apk);
		float dens = Float.parseFloat(System.getProperty("dens", "2.75"));
		int w = Integer.parseInt(System.getProperty("w", "1080")), h = Integer.parseInt(System.getProperty("h", "2340"));
		boolean dark = Boolean.getBoolean("dark"), news = Boolean.getBoolean("news");
		RuntimeEnvironment.setQualifiers("w" + (int) (w / dens) + "dp-h" + (int) (h / dens) + "dp-" + (w > h ? "land" : "port") + "-xxhdpi");
		ctx.getResources().getDisplayMetrics().widthPixels = w;
		ctx.getResources().getDisplayMetrics().heightPixels = h;
		TextSize.set(ctx, Float.parseFloat(System.getProperty("ts", "1")), false);
		BottomSheet.probe = true;
		FrameLayout root = new FrameLayout(ctx);
		BottomSheet sh = new BottomSheet(ctx);
		root.addView(sh, new FrameLayout.LayoutParams(-1, -1));
		sh.setDark(dark);
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < 40; i++) sb.append("Meteo Alarm Android arată vremea acolo unde ești, avertizările oficiale și, la nevoie, o navigare de avarie care merge fără internet. ").append(i).append("\n\n");
		sh.show("Meteo Alarm Android v2.341", sb.toString(), null, null, "Închide");
		sh.sizeBar(true);
		sh.setLeft(news ? "Despre" : "Ce e nou", new Runnable() { public void run() { } });
		ShadowLooper.idleMainLooper();
		for (int k = 0; k < 2; k++) {
			root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
			root.layout(0, 0, w, h);
			ShadowLooper.idleMainLooper();
		}
		root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
		root.layout(0, 0, w, h);
		ShadowLooper.idleMainLooper();
		Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
		Canvas c = new Canvas(b);
		c.drawColor(dark ? 0xFF10141C : 0xFFE9EEF6);
		root.draw(c);
		FileOutputStream f = new FileOutputStream(System.getProperty("out", "/tmp/sheet") + ".png");
		b.compress(Bitmap.CompressFormat.PNG, 100, f);
		f.close();
	}
}
