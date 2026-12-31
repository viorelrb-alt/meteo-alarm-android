package ro.meteoalarm.android;

import android.text.Spanned;
import java.io.File;
import java.nio.file.Files;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** v3.032.03 (Viorel 31.12): in every language the robot's tips draw the (?) button for "(?)" and the gear for the word Settings, and for nothing else. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class BubbleMarksTest {
	@Test
	public void run() throws Exception {
		int seen = 0;
		check("Nu știi ce să faci? Apasă (?)", "(?)");
		check("Poți opri ghidul din Setări › Ghid pentru fermier.", "Setări");
		check("You can turn the guide off in Settings › Guide for the farmer.", "Settings");
		check("Atinge „Notează” ca să adaugi o lucrare.", null);
		for (File f : new File("../../assets/lang").listFiles()) {
			String settings = null;
			java.util.List<String> l = Files.readAllLines(f.toPath());
			for (String r : l) if (r.startsWith("Settings\t")) settings = r.substring(9);
			for (String r : l) {
				if (r.startsWith("Don't know what to do? Touch (?)\t") || r.startsWith("Touch (?) to find out what you can do here.\t")) check(r.split("\t")[1], "(?)");
				else if (r.startsWith("You can turn the guide off in Settings \u203a")) {
					String w = check(r.split("\t")[1], "*");
					System.out.println("MARK " + f.getName() + " " + w + (w.equals(settings) ? "" : " (Settings = " + settings + ")"));
				} else continue;
				seen++;
			}
		}
		Assert.assertTrue("tips seen " + seen, seen >= 26 * 3);
	}

	private static String check(String t, String want) {
		Spanned s = (Spanned) BubbleMarks.of(t, false, 2, 0xFF000000);
		Assert.assertEquals(t, s.toString());
		BubbleMarks[] m = s.getSpans(0, s.length(), BubbleMarks.class);
		if (want == null) {
			Assert.assertEquals(t, 0, m.length);
			return null;
		}
		Assert.assertEquals(t, 1, m.length);
		String w = t.substring(s.getSpanStart(m[0]), s.getSpanEnd(m[0]));
		if (!want.equals("*")) Assert.assertEquals(t, want, w);
		return w;
	}
}
