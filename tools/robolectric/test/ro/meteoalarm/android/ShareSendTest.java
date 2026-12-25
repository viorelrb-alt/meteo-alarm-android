package ro.meteoalarm.android;

import android.content.Intent;
import android.content.res.AssetManager;
import android.net.Uri;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import java.lang.reflect.Method;
import java.util.Locale;

/** v2.344: what "Send the app" hands to the other app: the short text and the picture. Not part of the app. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class ShareSendTest {
	@Test
	public void run() throws Exception {
		Method add = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		add.setAccessible(true);
		add.invoke(RuntimeEnvironment.getApplication().getAssets(), System.getProperty("apk"));
		for (String lang : new String[] { "ro_RO", "en_GB", "de_DE" }) {
			String[] l = lang.split("_");
			Locale.setDefault(new Locale(l[0], l[1]));
			RuntimeEnvironment.setQualifiers(l[0] + "-r" + l[1] + "-w360dp-h780dp-port-xxhdpi");
			Fetcher.prefs(RuntimeEnvironment.getApplication()).edit().putString("lang", l[0]).apply();
			org.robolectric.android.controller.ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
			add.invoke(c.get().getAssets(), System.getProperty("apk"));
			MainActivity a = c.create().get();
			Method m = MainActivity.class.getDeclaredMethod("shareApp");
			m.setAccessible(true);
			m.invoke(a);
			Intent i = Shadows.shadowOf(a).getNextStartedActivity();
			Assert.assertEquals("image/jpeg", i.getType());
			Assert.assertNotNull(i.getParcelableExtra(Intent.EXTRA_STREAM));
			Assert.assertTrue((i.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
			System.out.println(lang + " file " + ApkProvider.pictureFile(a).length() + " B\n" + i.getStringExtra(Intent.EXTRA_TEXT));
		}
	}
}
