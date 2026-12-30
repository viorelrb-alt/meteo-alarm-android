package ro.meteoalarm.android;

import android.app.Activity;
import android.content.res.AssetManager;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * v3.031: the parcels' copies end in .mpj; the older .json copies are still listed, read and cleaned (the last 4 of both kept).
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE, shadows = ShadowPdf.class)
public class CopyExtTest {
	private static void put(File d, String name, String text) throws Exception {
		FileOutputStream o = new FileOutputStream(new File(d, name));
		o.write(text.getBytes("UTF-8"));
		o.close();
	}

	@Test
	public void run() throws Exception {
		Method add = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		add.setAccessible(true);
		add.invoke(RuntimeEnvironment.getApplication().getAssets(), System.getProperty("apk"));
		Activity a = Robolectric.buildActivity(Activity.class).create().get();
		File d = ParcelCopy.dir(a);
		for (File f : d.listFiles()) f.delete();
		String json = Backup.export(a, ParcelCopy.sel());
		// three older copies (.json), one other file, then copies by name
		put(d, "MeteoAlarm-parcele-2026-12-01-0900.json", json);
		put(d, "MeteoAlarm-parcele-2026-12-10-0900.json", json);
		put(d, "MeteoAlarm-parcele-2026-12-20-0900.json", json);
		put(d, "altceva.json", "x");
		put(d, "MeteoAlarm-parcele-2026-12-25-0900.txt", "x");
		List<File> list = ParcelCopy.copies(a);
		Assert.assertEquals("the older copies are listed", 3, list.size());
		// a new copy (as the automatic work writes it): .mpj, then the older ones beyond the last 4 go
		Method write = ParcelCopy.class.getDeclaredMethod("write", android.content.Context.class, String.class, long.class);
		write.setAccessible(true);
		long t = java.sql.Timestamp.valueOf("2026-12-28 09:00:00").getTime();
		write.invoke(null, a, json, t);
		Assert.assertTrue("the new copy is .mpj", new File(d, ParcelCopy.fileName(t)).isFile() && ParcelCopy.fileName(t).endsWith(".mpj"));
		write.invoke(null, a, json, t + 86400000L);
		write.invoke(null, a, json, t + 2 * 86400000L);
		list = ParcelCopy.copies(a);
		List<String> names = new ArrayList<String>();
		for (File f : list) names.add(f.getName());
		System.out.println("COPIES " + names);
		Assert.assertEquals("the last 4 of both are kept", ParcelCopy.KEEP, list.size());
		Assert.assertTrue("newest first and mixed: " + names, names.get(0).endsWith(".mpj") && names.get(3).endsWith(".json"));
		Assert.assertTrue("the oldest .json went: " + names, !names.contains("MeteoAlarm-parcele-2026-12-01-0900.json") && !names.contains("MeteoAlarm-parcele-2026-12-10-0900.json"));
		Assert.assertTrue("another file is left alone", new File(d, "altceva.json").isFile() && new File(d, "MeteoAlarm-parcele-2026-12-25-0900.txt").isFile());
		// the same content in both: an older .json copy and a new .mpj one both read back
		for (File f : list) {
			java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
			java.io.InputStream in = new java.io.FileInputStream(f);
			byte[] buf = new byte[8192];
			int n;
			while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
			in.close();
			Assert.assertNotNull(f.getName() + " reads back", Backup.read(b.toString("UTF-8")));
		}
		Assert.assertTrue("names", ParcelCopy.isCopy("x.mpj") && ParcelCopy.isCopy("x.json") && !ParcelCopy.isCopy("x.txt") && !ParcelCopy.isCopy(null));
		// the name the farmer sees: "Date parcele - dd.MM.yyyy.mpj"
		String nm = ParcelCopy.exportName(t);
		System.out.println("NAME " + nm);
		Assert.assertTrue(nm, nm.endsWith(".mpj") && nm.contains(" - "));
		System.out.println("OK copy-ext");
	}
}
