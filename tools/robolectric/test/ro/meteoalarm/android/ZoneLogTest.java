package ro.meteoalarm.android;

import android.app.Application;
import android.content.res.AssetManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.WarnZones;

/**
 * v3.022: the ZONE lines of the Log (conclusions for made-up feeds, then as written in the diary), and the Help text
 * about them and "What's new" drawn. -Dcfg=WxHxTEXTSCALExDARK,... -Dout=prefix. Not part of the app.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class ZoneLogTest {
	static final long NOW = System.currentTimeMillis();

	static String iso(long t) {
		SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'+00:00'", Locale.US);
		f.setTimeZone(TimeZone.getTimeZone("UTC"));
		return f.format(new Date(t));
	}

	static String entry(String zone, String title, long from, long until) {
		return "<entry><cap:areaDesc>" + zone + "</cap:areaDesc><title>" + title + " issued</title><cap:onset>" + iso(from) + "</cap:onset><cap:expires>" + iso(until) + "</cap:expires></entry>\n";
	}

	static String feed(String... entries) {
		StringBuilder b = new StringBuilder("<?xml version=\"1.0\"?><feed>\n");
		for (String e : entries) b.append(e);
		return b.append("</feed>").toString();
	}

	static void check(String what, String got, String want) {
		System.out.println("CHECK " + what + ": " + got);
		if (!got.contains(want)) throw new AssertionError(what + " expected " + want);
	}

	@Test
	public void run() throws Exception {
		Locale.setDefault(new Locale("ro", "RO"));
		long h = 3600000L;
		Cities.City pisa = new Cities.City("it", "Toscana", "Pisa", 43.7, 10.4, "Pisa");
		Cities.City fio = new Cities.City("it", "Sondrio", "Fiorenza", 46, 9.8, "");
		Cities.City ro = new Cities.City("Călărași", "Călărași", 44.2, 27.3);
		Cities.City odd = new Cities.City("it", "", "Borgo", 45, 9, "");
		String other = entry("Sardegna", "Yellow Wind Warning", NOW - h, NOW + h);
		check("none", WarnZones.verdict(WarnZones.legacy(feed(other)), pisa, NOW), "nicio avertizare în zona ta");
		check("empty feed", WarnZones.verdict(WarnZones.legacy(feed()), pisa, NOW), "0 avertizări în țară · nicio avertizare");
		check("found", WarnZones.verdict(WarnZones.legacy(feed(other, entry("Toscana", "Orange Rain Warning", NOW - h, NOW + h))), pisa, NOW), "AVERTIZARE GĂSITĂ pentru [Toscana]: cod portocaliu rain");
		check("expired", WarnZones.verdict(WarnZones.legacy(feed(entry("Toscana", "Orange Rain Warning", NOW - 2 * h, NOW - h))), pisa, NOW), "nicio avertizare activă");
		check("no code", WarnZones.verdict(WarnZones.legacy(feed(entry("Toscana", "Rain", NOW - h, NOW + h))), pisa, NOW), "codul de culoare nu e recunoscut");
		check("similar", WarnZones.verdict(WarnZones.legacy(feed(entry("Firenze", "Yellow Fog Warning", NOW - h, NOW + h))), fio, NOW), "nume asemănător, nepotrivit: [Firenze]");
		check("hyphen", WarnZones.verdict(WarnZones.legacy(feed(entry("Bistrita-Nasaud", "Yellow Fog Warning", NOW - h, NOW + h))), new Cities.City("Bistrița Năsăud", "Bistrița", 47, 24.5), NOW), "nume asemănător");
		check("romania found", WarnZones.verdict(WarnZones.legacy(feed(entry("Calarasi", "Yellow Fog Warning", NOW - h, NOW + h))), ro, NOW), "AVERTIZARE GĂSITĂ");
		check("unknown", WarnZones.verdict(WarnZones.legacy(feed(other)), odd, NOW), "NU E CUNOSCUTĂ");
		check("bad", WarnZones.verdict(WarnZones.legacy("<html>503</html>"), pisa, NOW), "format neașteptat");
		String json = "{\"warnings\":[{\"alert\":{\"info\":[{\"event\":\"Wind\",\"onset\":\"" + iso(NOW - h) + "\",\"expires\":\"" + iso(NOW + h)
				+ "\",\"parameter\":[{\"valueName\":\"awareness_level\",\"value\":\"2; yellow; Moderate\"},{\"valueName\":\"awareness_type\",\"value\":\"1; Wind\"}],\"area\":[{\"areaDesc\":\"Toscana\"}]}]}}]}";
		check("api found", WarnZones.verdict(WarnZones.api(json), pisa, NOW), "1 avertizări în țară · AVERTIZARE GĂSITĂ pentru [Toscana]: cod galben Wind");
		check("api bad", WarnZones.verdict(WarnZones.api("[]"), pisa, NOW), "format neașteptat");

		Application app = RuntimeEnvironment.getApplication();
		Method add = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		add.setAccessible(true);
		add.invoke(app.getAssets(), System.getProperty("apk"));
		// As the app writes it: twice the same zones, then a change; no answer from the server.
		Fetcher.zoneLog(app, pisa, feed(other), json, true);
		Fetcher.zoneLog(app, pisa, feed(other), json, true);
		Fetcher.zoneLog(app, pisa, feed(other, entry("Liguria", "Red Flood Warning", NOW - h, NOW + h)), null, true);
		Fetcher.zoneLog(app, pisa, null, null, false);
		String log = Log.export(app);
		int lists = 0, lines = 0;
		for (String l : log.split("\n")) {
			if (!l.contains(" ZONE ")) continue;
			System.out.println("LOG " + l);
			if (l.contains("zonele din feedul")) lists++;
			else lines++;
		}
		if (lines != 4 || lists != 3) throw new AssertionError("lines " + lines + " lists " + lists);

		BottomSheet.probe = true; // the probe draws a single-line Button's text off its box
		for (String cf : System.getProperty("cfg").split(",")) {
			String[] q = cf.split("x");
			int w = Integer.parseInt(q[0]), ht = Integer.parseInt(q[1]);
			RuntimeEnvironment.setQualifiers("ro-rRO-sw" + Math.min(w, ht) / 3 + "dp-w" + w / 3 + "dp-h" + ht / 3 + "dp-" + (w > ht ? "land" : "port") + (q[3].equals("1") ? "-night" : "-notnight") + "-xxhdpi");
			Fetcher.prefs(app).edit().putString("lang", "ro").apply();
			TextSize.set(app, Float.parseFloat(q[2]), false);
			for (String which : new String[] { "help", "news" }) {
				org.robolectric.android.controller.ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
				add.invoke(c.get().getAssets(), System.getProperty("apk"));
				MainActivity a = c.create().get();
				((WeatherView) ShareShotTest.get(a, "view")).screen.dark = q[3].equals("1");
				Method m = MainActivity.class.getDeclaredMethod(which.equals("help") ? "help" : "about");
				m.setAccessible(true);
				m.invoke(a);
				View root = top(a);
				String out = System.getProperty("out") + "-" + which + "-" + cf + ".png";
				ShareShotTest.shot(root, w, ht, out);
				if (which.equals("help")) {
					EditText s = find(root);
					s.setText("Rândurile ZONE");
					Object panel = s.getParent();
					while (!(panel instanceof HelpPanel)) panel = ((View) panel).getParent();
					java.lang.reflect.Field run = HelpPanel.class.getDeclaredField("doSearch");
					run.setAccessible(true);
					((Runnable) run.get(panel)).run();
					org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
					ShareShotTest.shot(root, w, ht, out);
					View line = holds(root, "Rândurile ZONE");
					if (line == null) throw new AssertionError("help text missing");
					int y = 0;
					View up = line;
					while (!(up.getParent() instanceof android.widget.ScrollView)) {
						y += up.getTop();
						up = (View) up.getParent();
					}
					android.widget.TextView t = (android.widget.TextView) line;
					int at = t.getText().toString().indexOf("Rândurile ZONE");
					y += t.getLayout().getLineTop(t.getLayout().getLineForOffset(at));
					((android.widget.ScrollView) up.getParent()).scrollTo(0, Math.max(0, y - ht / 8));
					org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
					ShareShotTest.shot(root, w, ht, out);
				} else {
					View news = text(root, "nou");
					if (news != null) {
						news.performClick();
						org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
						ShareShotTest.shot(top(a), w, ht, out);
						for (int z = 0; z < 3; z++) org.robolectric.shadows.ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS);
						ShareShotTest.shot(top(a), w, ht, out);
					}
				}
			}
		}
	}

	static View top(MainActivity a) {
		android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
		return d != null && d.isShowing() ? d.getWindow().getDecorView() : a.getWindow().getDecorView();
	}

	static EditText find(View v) {
		if (v instanceof EditText) return (EditText) v;
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
			EditText e = find(((ViewGroup) v).getChildAt(i));
			if (e != null) return e;
		}
		return null;
	}

	static View holds(View v, String part) {
		if (v instanceof android.widget.TextView && !(v instanceof EditText) && ((android.widget.TextView) v).getText().toString().contains(part)) return v;
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
			View e = holds(((ViewGroup) v).getChildAt(i), part);
			if (e != null) return e;
		}
		return null;
	}

	static View text(View v, String part) {
		if (v instanceof android.widget.TextView && v.hasOnClickListeners() && ((android.widget.TextView) v).getText().toString().toLowerCase().contains(part)) return v;
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
			View e = text(((ViewGroup) v).getChildAt(i), part);
			if (e != null) return e;
		}
		return null;
	}
}
