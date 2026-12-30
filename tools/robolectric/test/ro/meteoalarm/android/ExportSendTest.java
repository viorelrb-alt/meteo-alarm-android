package ro.meteoalarm.android;

import android.app.Activity;
import android.content.ContentProvider;
import android.content.Intent;
import android.content.res.AssetManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.030.03: "Send a copy" sends the parcels' file, not the app: the address handed to the other app is
 * opened as that app would open it and compared with the written file, in every language.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class ExportSendTest {
	private static byte[] all(InputStream in) throws Exception {
		ByteArrayOutputStream o = new ByteArrayOutputStream();
		byte[] b = new byte[8192];
		for (int n; (n = in.read(b)) > 0;) o.write(b, 0, n);
		in.close();
		return o.toByteArray();
	}

	private static void refused(ContentProvider p, String path) {
		Uri u = Uri.parse("content://" + ApkProvider.AUTHORITY + path);
		try {
			p.openFile(u, "r").close();
			Assert.fail("opened " + path);
		} catch (FileNotFoundException expected) {
		} catch (java.io.IOException e) {
			Assert.fail(e.toString());
		}
		Assert.assertNull(path, p.getType(u));
		Assert.assertEquals(path, 0, p.query(u, null, null, null, null).getCount());
	}

	@Test
	public void run() throws Exception {
		Method add = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		add.setAccessible(true);
		add.invoke(RuntimeEnvironment.getApplication().getAssets(), System.getProperty("apk"));
		ContentProvider p = Robolectric.buildContentProvider(ApkProvider.class).create(ApkProvider.AUTHORITY).get();
		Activity a = Robolectric.buildActivity(Activity.class).create().get();
		add.invoke(a.getAssets(), System.getProperty("apk"));
		Fetcher.prefs(a).edit().putString("parcels", "").apply();
		File apk = ApkProvider.file(a);
		FileOutputStream out = new FileOutputStream(apk);
		out.write("APK".getBytes("UTF-8"));
		out.close();

		int langs = 0;
		File[] files = new File("../../assets/lang").listFiles();
		java.util.List<String> codes = new java.util.ArrayList<String>();
		codes.add("ro");
		codes.add("en");
		for (File f : files) codes.add(f.getName().replace(".txt", ""));
		for (String code : codes) {
			File f = new File("../../assets/lang/" + code + ".txt");
			Tr.set(code, f.exists() ? new String(all(new FileInputStream(f)), "UTF-8") : "");
			Method share = DataPorter.class.getDeclaredMethod("shareData");
			share.setAccessible(true);
			DataPorter porter = new DataPorter(a, false, 31, 32, null);
			java.lang.reflect.Field sel = DataPorter.class.getDeclaredField("exportSel");
			sel.setAccessible(true);
			sel.set(porter, ParcelCopy.sel());
			Assert.assertTrue(code, (Boolean) share.invoke(porter));
			Intent chooser = Shadows.shadowOf(a).getNextStartedActivity();
			Intent send = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
			Uri u = send.getParcelableExtra(Intent.EXTRA_STREAM);
			String name = ParcelCopy.exportName(System.currentTimeMillis());
			File written = new File(new File(a.getCacheDir(), "data"), name);
			Assert.assertTrue(code + " " + name, written.isFile());
			ParcelFileDescriptor fd = p.openFile(u, "r");
			byte[] got = all(new ParcelFileDescriptor.AutoCloseInputStream(fd));
			Assert.assertArrayEquals(code, all(new FileInputStream(written)), got);
			Assert.assertNotNull(code, Backup.read(new String(got, "UTF-8")));
			// v3.031: a parcels' copy ends in .mpj, with the type the phone's Save keeps as it is (octet-stream); nothing asks for application/json
			Assert.assertTrue(code + " " + name, name.endsWith(".mpj"));
			Assert.assertEquals(code, ParcelCopy.MIME, send.getType());
			Assert.assertEquals(code, ParcelCopy.MIME, p.getType(u));
			Cursor c = p.query(u, null, null, null, null);
			Assert.assertTrue(c.moveToFirst());
			Assert.assertEquals(code, name, c.getString(c.getColumnIndex(OpenableColumns.DISPLAY_NAME)));
			Assert.assertEquals(code, got.length, c.getLong(c.getColumnIndex(OpenableColumns.SIZE)));
			System.out.println(code + " OK " + u + " " + got.length + " B");
			langs++;
		}
		Assert.assertEquals("APK", new String(all(new ParcelFileDescriptor.AutoCloseInputStream(p.openFile(ApkProvider.uri(), "r"))), "UTF-8"));
		for (String bad : new String[] { "/data/x.txt", "/data/..%2Fupdate%2Fx.json", "/data/..%5Cx.json", "/data/.x.json",
				"/data/a/b.json", "/other/x.json", "/x.json", "/data/..%2Fupdate%2Fx.mpj", "/data/..%5Cx.mpj", "/data/.x.mpj", "/data/a/b.mpj", "/other/x.mpj", "/x.mpj", "" }) refused(p, bad);
		System.out.println("OK export-send " + langs + " languages");
	}
}
