package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Theme;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * v2.347: a parcel's page with a pre-harvest interval, the treatment form and the harvest sheet (CropUi), and checks of
 * CropStore.phiUntil. -Dw -Dh -Dts -Ddark -Dout -Dlang=en
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class CropShotTest {
	/** v3.032.02 (Viorel 31.12): the small notes and the sources keep one size, whatever the app's text size. */
	static final String[] NOTES = { "Sursa: ", "Valori: prognoza Open-Meteo", "Ordinea din listă", "Atinge o parcelă ca s", "Atinge o localitate ca s", "Completezi doar ce", "Faza observată apare", "După salvare, cultura",
			"Pierderea intră în istoricul parcelei. ", "O atingere pe o înreg", "Prognoza producției, ca", "Se salvează în Desc", "Timpul de pauză și vremea", "Aici poate bălti", "Parcelele șterse se", "Vremea se ia din aceeași",
			"Aici se scrie doar", "Se deschide aplicația Google", "La acest interval", "Aplicația păstrează singură", "La import alegi", "Alt fișier: fereastra", "Harta de sol nu e", "Scrii doar ce spune", "Un punct de relief are",
			"Descărcat ultima oară", "Poți continua să lucrezi", "Tragi punctul pe margine", "Lasă gol ca să se", "Punctul se pune pe marg", "Statisticile folosesc", "Schimbarea culturii sau", "Pe hartă colțurile se",
			"Cea timpurie se coace", "Atinge o oră pentru", "Estimare a modelului", "ΔT = temperatura", "Calcul: ", "La fiecare reîmprospătare" };

	static void smallNotes(View v) {
		if (v instanceof android.widget.TextView && v.isShown()) {
			android.widget.TextView t = (android.widget.TextView) v;
			String s = t.getText().toString();
			for (String n : NOTES) if (s.startsWith(n)) {
				float sp = t.getTextSize() / v.getResources().getDisplayMetrics().scaledDensity;
				System.out.println("NOTE " + sp + " " + n);
				if (sp > 13.05f) throw new AssertionError("a small note grew with the text: " + sp + " sp: " + s);
			}
		}
		if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) smallNotes(((android.view.ViewGroup) v).getChildAt(i));
	}

	static void shot(View v, int w, int h, boolean dark, String out) throws Exception {
		smallNotes(v);
		for (int k = 0; k < 2; k++) {
			v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
			v.layout(0, 0, w, h);
			ShadowLooper.idleMainLooper();
		}
		// the test's own window may lay the view out again at its size: the asked size is set last
		v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
		v.layout(0, 0, w, h);
		preDraw(v); // centred one-line texts get their place (the window does this on a phone)
		Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
		Canvas c = new Canvas(b);
		c.drawColor(Theme.page(dark));
		v.draw(c);
		FileOutputStream f = new FileOutputStream(out);
		b.compress(Bitmap.CompressFormat.PNG, 100, f);
		f.close();
	}

	private static void preDraw(View v) {
		if (v instanceof android.widget.TextView) ((android.widget.TextView) v).onPreDraw();
		if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) preDraw(((android.view.ViewGroup) v).getChildAt(i));
	}

	static Crops.Ev ev(Context ctx, long id, String kind, String where, String date, String... kv) {
		Crops.Ev e = CropStore.ev(kind, where);
		e.date = date;
		for (int i = 0; i < kv.length; i += 2) e.put(kv[i], kv[i + 1]);
		CropStore.add(ctx, id, e);
		return e;
	}

	static void same(String want, String got, String what) {
		if (!want.equals(got)) throw new AssertionError(what + ": " + got + ", not " + want);
	}

	@Test
	public void run() throws Exception {
		Activity a = Robolectric.buildActivity(Activity.class).setup().get();
		a.setTheme(android.R.style.Theme_DeviceDefault_Light_NoActionBar);
		AssetManager am = a.getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		if ("en".equals(System.getProperty("lang"))) ro.meteoalarm.android.core.Tr.set("en", null);
		int w = Integer.getInteger("w", 1080), h = Integer.getInteger("h", 2340);
		boolean dark = Boolean.getBoolean("dark");
		RuntimeEnvironment.setQualifiers("w" + w / 3 + "dp-h" + h / 3 + "dp-" + (w > h ? "land" : "port") + "-xxhdpi");
		a.getResources().getDisplayMetrics().widthPixels = w;
		a.getResources().getDisplayMetrics().heightPixels = h;
		TextSize.set(a, Float.parseFloat(System.getProperty("ts", "1")), false);
		String today = String.format(Locale.US, "%tF", new java.util.Date());

		// the interval: whole parcel / one subparcel / ended / ended by a harvest / no interval
		ev(a, 1, Crops.TREAT, "", Agro.plus(today, -3), "product", "X", "phi", "14");
		same(Agro.plus(today, 11), CropStore.phiUntil(a, 1, "", today), "whole");
		same(Agro.plus(today, 11), CropStore.phiUntil(a, 1, "B", today), "whole counts for B");
		ev(a, 1, Crops.TREAT, "A", today, "product", "Y", "phi", "30");
		same(Agro.plus(today, 30), CropStore.phiUntil(a, 1, "A", today), "A");
		same(Agro.plus(today, 11), CropStore.phiUntil(a, 1, "B", today), "A not for B");
		ev(a, 2, Crops.TREAT, "", Agro.plus(today, -20), "product", "X", "phi", "14");
		ev(a, 2, Crops.TREAT, "", today, "product", "old, no phi");
		ev(a, 2, Crops.TREAT, "", today, "product", "zero", "phi", "0");
		same("", CropStore.phiUntil(a, 2, "", today), "ended or none");
		ev(a, 3, Crops.TREAT, "", Agro.plus(today, -5), "product", "X", "phi", "14");
		ev(a, 3, Crops.HARVEST, "", Agro.plus(today, -1), "crop", "wheat");
		same("", CropStore.phiUntil(a, 3, "", today), "harvested since");

		Parcels.Parcel p = new Parcels.Parcel();
		p.id = 7;
		p.name = "4";
		p.lat = 44.2;
		p.lon = 27.3;
		p.crop = "wheat";
		p.sow = Agro.plus(today, -80);
		p.ctype = Agro.crop("wheat") != null ? Agro.crop("wheat").type : 0;
		CropStore.state(a, p);
		CropStore.used(a, "Fungicid X"); // the "Used before" row, as after the first treatment
		Crops.Ev t = ev(a, 7, Crops.TREAT, "", Agro.plus(today, -2), "product", "Fungicid X", "type", "fungicide", "dose", "0.8", "unit", "l/ha", "phi", "14");

		UiKit k = new UiKit(a, dark);
		FrameLayout root = new FrameLayout(a);
		CropUi u = new CropUi(a, k, new Runnable() {
			public void run() {
			}
		});
		ScrollView sv = new ScrollView(a);
		android.widget.LinearLayout col = k.col();
		col.setPadding(k.px(14), k.px(10), k.px(14), k.px(10));
		col.addView(u.block(p, root));
		sv.addView(col);
		root.addView(sv);
		String out = System.getProperty("out", "/tmp/crop");
		shot(root, w, h, dark, out + "-1parcel.png");
		u.treatment(p, t);
		shot(root, w, h, dark, out + "-2treat.png");
		scrollDown(root);
		shot(root, w, h, dark, out + "-3treat-end.png");
		u.harvest(p, 0);
		shot(root, w, h, dark, out + "-4harvest.png");
		u.irrigation(p, null);
		shot(root, w, h, dark, out + "-5irrig.png");
		u.measurement(p, null);
		shot(root, w, h, dark, out + "-6meas.png");
		u.note(p, null);
		shot(root, w, h, dark, out + "-7note.png");
		u.phase(p, 0);
		shot(root, w, h, dark, out + "-8phase.png");
		u.history(p);
		shot(root, w, h, dark, out + "-9hist.png");
	}

	/** The open sheet to its end. */
	private static void scrollDown(View v) {
		if (v instanceof ScrollView) ((ScrollView) v).scrollTo(0, 100000);
		if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) scrollDown(((android.view.ViewGroup) v).getChildAt(i));
	}
}
