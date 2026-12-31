package ro.meteoalarm.android;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.concurrent.TimeUnit;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import android.widget.PopupWindow;

/**
 * v3.032.03 (Viorel 31.12): a small note keeps one size at any "Aa" and any phone font size, takes three rows at
 * most; when cut with "…" a tap shows it whole in a bubble that goes after 4 seconds; a whole one takes no tap.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class NoteBubbleTest {
	@Test
	public void run() throws Exception {
		String out = System.getProperty("out");
		boolean dark = Boolean.parseBoolean(System.getProperty("dark", "false"));
		float font = Float.parseFloat(System.getProperty("ts", "1"));
		for (String q : new String[] { "w320dp-h640dp-port-xhdpi", "w892dp-h412dp-land-420dpi" }) {
			RuntimeEnvironment.setQualifiers(q);
			RuntimeEnvironment.setFontScale(font);
			Activity a = Robolectric.buildActivity(Activity.class).setup().visible().get();
			TextSize.set(a, font, false);
			float dp = a.getResources().getDisplayMetrics().density;
			int w = a.getResources().getDisplayMetrics().widthPixels, h = a.getResources().getDisplayMetrics().heightPixels;
			LinearLayout col = new LinearLayout(a);
			col.setOrientation(LinearLayout.VERTICAL);
			col.setPadding((int) (16 * dp), h / 3, (int) (16 * dp), 0);
			col.setBackgroundColor(dark ? 0xFF10151C : 0xFFFFFFFF);
			TextView shortNote = note(a, "Sursa: Open-Meteo.com", dark);
			StringBuilder b = new StringBuilder();
			for (int i = 0; i < 12; i++) b.append("Ultimele 4 copii automate; se pierd dacă ștergi aplicația. ");
			TextView longNote = note(a, b.toString(), dark);
			col.addView(shortNote);
			col.addView(longNote);
			a.setContentView(col);
			ShadowLooper.idleMainLooper();
			for (TextView t : new TextView[] { shortNote, longNote }) Assert.assertEquals(TextSize.NOTE * dp, t.getTextSize(), 0.5f);
			Assert.assertFalse("a whole note is cut", TextSize.cut(shortNote));
			Assert.assertFalse("a whole note takes the tap", shortNote.hasOnClickListeners());
			Assert.assertTrue("a long note is not cut", TextSize.cut(longNote));
			Assert.assertTrue("a cut note takes no tap", longNote.hasOnClickListeners());
			Assert.assertTrue(longNote.getLineCount() >= 1 && longNote.getHeight() < longNote.getLineHeight() * 4);
			longNote.performClick();
			ShadowLooper.idleMainLooper();
			PopupWindow p = org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getLatestPopupWindow();
			Assert.assertTrue("no bubble", p != null && p.isShowing());
			Assert.assertEquals(b.toString(), ((TextView) p.getContentView()).getText().toString());
			Assert.assertTrue("the bubble is wider than the screen", p.getWidth() <= w);
			CropShotTest.shot(col, w, h, dark, out + "-nota-" + w + ".png");
			View bubble = p.getContentView();
			CropShotTest.shot(bubble, p.getWidth(), p.getHeight(), dark, out + "-bula-" + w + ".png");
			ShadowLooper.idleMainLooper(3900, TimeUnit.MILLISECONDS);
			Assert.assertTrue("gone before 4 s", p.isShowing());
			ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS);
			Assert.assertFalse("still there after 4 s", p.isShowing());
		}
	}

	private static TextView note(Activity a, String s, boolean dark) {
		TextView t = new TextView(a);
		t.setText(s);
		t.setTextColor(dark ? 0xFFAEB7C4 : 0xFF5F6B7A);
		return TextSize.fixed(t, 13);
	}
}
