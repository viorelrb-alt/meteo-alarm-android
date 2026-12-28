package ro.meteoalarm.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.023.03 (Viorel 28.12): a model of the first page of a parcel's PDF report ("Terenul parcelei"), with made-up
 * figures and marked as an example, for Help and the tutorial. PdfTerrain draws the real one.
 */
final class PdfSample extends View {
	private static final float W = 360, H = 236;
	private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

	PdfSample(Context c) {
		super(c);
		setContentDescription(Tr.t("Parcel terrain", "Terenul parcelei") + ", " + Tr.t("example", "exemplu"));
	}

	@Override
	protected void onMeasure(int wm, int hm) {
		float max = 420 * getResources().getDisplayMetrics().density;
		int w = (int) Math.min(MeasureSpec.getSize(wm), max);
		setMeasuredDimension(w, Math.round(w * H / W));
	}

	private void text(Canvas c, String s, float x, float y, float size, boolean bold, int colour, float width) {
		p.setStyle(Paint.Style.FILL);
		p.setShader(null);
		p.setColor(colour);
		p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
		p.setTextSize(size);
		while (size > 5 && p.measureText(s) > width) p.setTextSize(size -= 0.5f);
		c.drawText(s, x, y, p);
	}

	@Override
	protected void onDraw(Canvas c) {
		float k = getWidth() / W;
		c.scale(k, k);
		p.setStyle(Paint.Style.FILL);
		p.setColor(0xFFFFFFFF);
		c.drawRoundRect(new RectF(0, 0, W, H), 8, 8, p);
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeWidth(1);
		p.setColor(0xFF999999);
		c.drawRoundRect(new RectF(0.5f, 0.5f, W - 0.5f, H - 0.5f), 8, 8, p);
		text(c, Tr.t("Parcel terrain", "Terenul parcelei").toUpperCase(), 10, 18, 11, true, 0xFF000000, 220);
		text(c, Tr.t("example", "exemplu").toUpperCase(), 270, 18, 11, true, 0xFF9A4B00, 80);
		// the field, lower ground green, higher orange
		Path f = new Path();
		f.moveTo(30, 52);
		f.lineTo(180, 38);
		f.lineTo(196, 166);
		f.lineTo(44, 184);
		f.close();
		p.setStyle(Paint.Style.FILL);
		p.setShader(new LinearGradient(30, 40, 196, 180, new int[] { 0xFFF2A65A, 0xFFD9D27A, 0xFF7CC08A }, null, Shader.TileMode.CLAMP));
		c.drawPath(f, p);
		p.setShader(null);
		// the lower place, hatched
		RectF low = new RectF(122, 122, 176, 160);
		p.setColor(0xFF2B6CB0);
		c.drawOval(low, p);
		c.save();
		Path o = new Path();
		o.addOval(low, Path.Direction.CW);
		c.clipPath(o);
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeWidth(1.4f);
		p.setColor(0xFFBFD6FA);
		for (float x = 84; x < 180; x += 7) c.drawLine(x, 162, x + 40, 120, p);
		c.restore();
		p.setStyle(Paint.Style.STROKE);
		p.setColor(0xFF1A1A1A);
		p.setStrokeWidth(1.6f);
		c.drawPath(f, p);
		// the way the ground falls
		c.drawLine(70, 76, 108, 112, p);
		c.drawLine(108, 112, 96, 111, p);
		c.drawLine(108, 112, 107, 100, p);
		// north and scale
		c.drawLine(196, 30, 196, 54, p);
		c.drawLine(196, 30, 192, 38, p);
		c.drawLine(196, 30, 200, 38, p);
		text(c, "N", 192, 66, 9, true, 0xFF000000, 12);
		p.setStyle(Paint.Style.STROKE);
		p.setColor(0xFF1A1A1A);
		c.drawLine(14, 202, 74, 202, p);
		c.drawLine(14, 198, 14, 206, p);
		c.drawLine(74, 198, 74, 206, p);
		text(c, "100 m", 80, 206, 9, false, 0xFF000000, 60);
		// the figures
		String[][] r = { { Tr.t("Height difference", "Denivelare"), Tr.t("about %s m", "circa %s m").replace("%s", "3") },
				{ Tr.t("Slope", "Pantă"), "1–3 %" }, { Tr.t("Falls towards", "Coboară spre"), Tr.t("south-east", "sud-est") },
				{ Tr.t("Where water may gather", "Unde se poate aduna apa"), Tr.t("%n place · about %s ha", "%n loc · circa %s ha").replace("%n", "1").replace("%s", "0,3") } };
		float y = 46;
		for (String[] row : r) {
			text(c, row[0], 214, y, 9, false, 0xFF555555, 138);
			text(c, row[1], 214, y + 15, 11.5f, true, 0xFF000000, 138);
			y += 36;
		}
		text(c, Tr.t("water may gather here (also hatched, for black and white)", "aici se poate aduna apa (și cu hașură, pentru alb-negru)"), 14, 224, 9, false, 0xFF2B6CB0, 334);
	}
}
