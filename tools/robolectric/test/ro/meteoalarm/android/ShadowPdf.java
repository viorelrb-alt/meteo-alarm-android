package ro.meteoalarm.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.pdf.PdfDocument;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** Robolectric cannot write a PDF: this draws every page of PdfDocument on a bitmap (2 px a point) kept for the test. */
@Implements(PdfDocument.class)
public class ShadowPdf {
	static final List<Bitmap> PAGES = new ArrayList<Bitmap>();

	@Implementation
	protected PdfDocument.Page startPage(PdfDocument.PageInfo info) throws Exception {
		Bitmap b = Bitmap.createBitmap(info.getPageWidth() * 2, info.getPageHeight() * 2, Bitmap.Config.ARGB_8888);
		b.eraseColor(Color.WHITE);
		PAGES.add(b);
		Canvas c = new Canvas(b);
		c.scale(2, 2);
		Constructor<?> k = null;
		for (Constructor<?> x : PdfDocument.Page.class.getDeclaredConstructors())
			for (Class<?> t : x.getParameterTypes()) if (t == Canvas.class) k = x;
		k.setAccessible(true);
		Class<?>[] types = k.getParameterTypes();
		Object[] v = new Object[types.length];
		for (int i = 0; i < types.length; i++) v[i] = types[i] == Canvas.class ? c : types[i] == PdfDocument.PageInfo.class ? info : null;
		return (PdfDocument.Page) k.newInstance(v);
	}

	@Implementation
	protected void finishPage(PdfDocument.Page page) {
	}

	@Implementation
	protected void writeTo(OutputStream out) {
	}

	@Implementation
	protected void close() {
	}

	static void save(String prefix) throws Exception {
		for (int i = 0; i < PAGES.size(); i++) {
			FileOutputStream f = new FileOutputStream(prefix + "-p" + (i + 1) + ".png");
			PAGES.get(i).compress(Bitmap.CompressFormat.PNG, 100, f);
			f.close();
		}
		PAGES.clear();
	}
}
