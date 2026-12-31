package ro.meteoalarm.android;

import android.app.Activity;
import android.content.res.AssetManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.lang.reflect.Method;

/** MACHETĂ: parcel shapes at the real sizes (3 px per dp), on light and dark cards. Not part of the app. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class ShapeSheetTest {
	static final float[][][] P = {
		{ { 0, 20, 40, 0, 100, 12, 90, 55, 15, 60 } },
		{ { 0, 0, 180, 8, 180, 30, 0, 22 } },
		{ { 0, 0, 40, 0, 40, 45, 100, 45, 100, 70, 0, 70 } },
		{ { 0, 0, 45, 0, 42, 28, 40, 60, 0, 60 }, { 45, 0, 100, 0, 100, 28, 42, 28 }, { 42, 28, 100, 28, 100, 60, 40, 60 } },
		{ { 0, 0, 400, 6, 400, 20, 0, 14 } },
		{ { 10, 0, 60, 10, 90, 45, 55, 100, 0, 70 } },
	};
	static final String[] NAME = { "pentagon", "lungă 8:1", "formă de L", "3 subparcele", "foarte îngustă 28:1", "triunghi/ascuțită" };

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		Activity a = Robolectric.buildActivity(Activity.class).setup().get();
		for (final boolean dark : new boolean[] { false, true }) {
			View v = new View(a) {
				@Override
				protected void onDraw(Canvas c) {
					Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
					float d = 3;
					c.drawColor(dark ? 0xFF0A0A0A : 0xFFFFFFFF);
					p.setColor(dark ? 0xFF1C1C1C : 0xFFF4F4F4);
					c.drawRoundRect(new RectF(12, 12, 1068, 12 + 80 * d * P.length / 1 + 30), 36, 36, p);
					int[] sz = { 56, 40, 28, 20 };
					int[] one = { 0xFFE3C35A };
					int[] tri = { 0xFFD9B44A, 0xFFF0B429, 0xFF9DB35C };
					p.setTextSize(30);
					p.setColor(dark ? 0xFFAAAAAA : 0xFF555555);
					for (int s = 0; s < sz.length; s++) c.drawText(sz[s] + " dp", 330 + s * 180, 52, p);
					for (int r = 0; r < P.length; r++) {
						float y = 70 + r * 80 * d;
						p.setColor(dark ? 0xFFEEEEEE : 0xFF111111);
						p.setTextSize(30);
						c.drawText(NAME[r], 40, y + 100, p);
						for (int s = 0; s < sz.length; s++) {
							float w = sz[s] * d;
							ParcelShape.draw(c, p, 330 + s * 180, y + (200 - w) / 2, w, w, P[r], P[r].length == 3 ? tri : one, Math.max(1.5f, sz[s] / 56f * 1.6f) * d / 3 * 3 / 3, 1f);
						}
					}
				}
			};
			CropShotTest.shot(v, 1080, 12 + 80 * 3 * P.length + 130, dark, System.getProperty("out") + (dark ? "-dark.png" : "-light.png"));
		}
	}
}
