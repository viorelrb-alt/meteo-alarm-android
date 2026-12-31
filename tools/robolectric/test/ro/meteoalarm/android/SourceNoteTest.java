package ro.meteoalarm.android;

import android.app.Activity;
import android.widget.FrameLayout;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** v3.032.02 (Viorel 31.12): "Sursa:" in the weather bubbles and in the earthquake card keeps one small size at any text size (checked by CropShotTest.shot). */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class SourceNoteTest {
	@Test
	public void run() throws Exception {
		String out = System.getProperty("out");
		for (int land = 0; land < 2; land++) for (float ts : new float[] { 1f, 1.5f, 1.8f }) {
			RuntimeEnvironment.setQualifiers(land == 0 ? "w412dp-h892dp-port-420dpi" : "w892dp-h412dp-land-420dpi");
			Activity a = Robolectric.buildActivity(Activity.class).setup().get();
			TextSize.set(a, ts, false);
			int w = land == 0 ? 1080 : 2340, h = land == 0 ? 2340 : 1080;
			List<String[]> info = new ArrayList<String[]>();
			info.add(new String[] { "title", "Cod galben" });
			info.add(new String[] { "t", "Vânt puternic, rafale de 55-65 km/h." });
			info.add(new String[] { "s", "Sursa: MeteoAlarm (ANM), pentru Călărași" });
			info.add(new String[] { "s", "Valori: prognoza Open-Meteo pentru intervalul avertizării." });
			FrameLayout root = new FrameLayout(a);
			root.setBackgroundColor(0xFFFFFFFF);
			Bubble b = new Bubble(a, Fonts.reg(a), Fonts.bold(a));
			root.addView(b, new FrameLayout.LayoutParams(-1, -1));
			root.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY));
			root.layout(0, 0, w, h);
			b.show(new float[] { 300, 300, 100, 100 }, 900, "Cod galben", Bubble.info(info), false, null);
			CropShotTest.shot(root, w, h, ts == 1.5f, out + "-bula-" + land + "-" + ts + ".png");
			android.widget.LinearLayout col = new android.widget.LinearLayout(a);
			col.setOrientation(1);
			col.setBackgroundColor(0xFFFFFFFF);
			QuakeCard.more(col, a, info, false, Fonts.reg(a), Fonts.bold(a), ts);
			CropShotTest.shot(col, w, h, false, out + "-cutremur-" + land + "-" + ts + ".png");
		}
	}
}
