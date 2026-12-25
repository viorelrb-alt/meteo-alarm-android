package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Context;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.File;
import java.nio.file.Files;

/** v2.342: an exception nobody caught, and the exit reasons of Android, reach the log. Prints the end of the log. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class CrashLogTest {
	@Test
	public void run() throws Exception {
		Activity a = Robolectric.buildActivity(Activity.class).setup().get();
		Context ctx = a;
		Log.init(ctx);
		Log.screen = new Log.Screen() {
			public String now() {
				return "NAVIGARE ecran poziția, mod 1, 1.5 m/px";
			}
		};
		Log.crash(ctx, Thread.currentThread(), new RuntimeException("Canvas: trying to draw too large bitmap", new IllegalStateException("cauza")));
		Log.exits(ctx);
		File[] fs = new File(ctx.getFilesDir(), "log").listFiles();
		boolean found = false;
		for (File f : fs) {
			for (String l : Files.readAllLines(f.toPath())) if (l.contains("OPRIRE")) {
				System.out.println("LOG " + l);
				found = true;
			}
		}
		if (!found) throw new AssertionError("nothing written");
	}
}
