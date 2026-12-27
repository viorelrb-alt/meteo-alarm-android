package ro.meteoalarm.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ro.meteoalarm.android.core.Tr;

/**
 * v3.014 (Viorel 27.12, mockup of the PDF sheet): "Terenul parcelei" on the first page of the parcel's PDF: the
 * relief drawn by the same code as the map's Terrain layer (the lower ground green, the higher orange, the lower
 * places blue and hatched, the arrow downhill), a north arrow and a scale bar on the left, the figures on the right.
 * In colour; if the farmer prints it black and white it is his choice, and the hatching still shows.
 */
final class PdfTerrain {
	static final float W = 270, H = 214;

	private PdfTerrain() {
	}

	/** True when the parcel has its terrain (corners and the downloaded relief). */
	static boolean has(Context ctx, Parcels.Parcel p) {
		return p != null && p.corners != null && p.corners.length >= 6 && ParcelData3.Terrain.load(ctx, p.id) != null;
	}

	/** Draws the block at (X, Y) over WIDTH points; returns its height. */
	static float draw(Context ctx, Parcels.Parcel p, Canvas c, float x, float y, float width, Paint text, Paint bold, Paint line) {
		final TerrainLayer.Item it = TerrainLayer.item(ctx, p.id, p.name, p.corners);
		if (it == null) return 0;
		it.outline = true;
		float y0 = y;
		bold.setTextSize(10.5f);
		c.drawText(Tr.t("Parcel terrain", "Terenul parcelei").toUpperCase(Locale.getDefault()), x, y + 9, bold);
		y += 13;
		c.drawLine(x, y, x + width, y, line);
		y += 8;
		// --- the drawing
		RectF box = new RectF(x, y, x + W, y + H);
		Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
		fill.setColor(0xFFF1F1EC);
		c.drawRoundRect(box, 6, 6, fill);
		double minLa = 1e9, maxLa = -1e9, minLo = 1e9, maxLo = -1e9;
		for (int i = 0; i < p.corners.length / 2; i++) {
			minLa = Math.min(minLa, p.corners[2 * i]);
			maxLa = Math.max(maxLa, p.corners[2 * i]);
			minLo = Math.min(minLo, p.corners[2 * i + 1]);
			maxLo = Math.max(maxLo, p.corners[2 * i + 1]);
		}
		final double cosLa = Math.cos(Math.toRadians((minLa + maxLa) / 2));
		double wM = (maxLo - minLo) * cosLa * 111320, hM = (maxLa - minLa) * 111320;
		float pad = 16;
		final float s = (float) Math.min((W - 2 * pad) / Math.max(1, wM), (H - 2 * pad) / Math.max(1, hM)); // points per metre
		final float cx = box.centerX(), cy = box.centerY();
		final double midLa = (minLa + maxLa) / 2, midLo = (minLo + maxLo) / 2;
		TerrainLayer.Proj proj = new TerrainLayer.Proj() {
			public float[] pixelOf(double lat, double lon) {
				return new float[] { cx + (float) ((lon - midLo) * cosLa * 111320 * s), cy - (float) ((lat - midLa) * 111320 * s) };
			}
		};
		c.save();
		c.clipRect(box);
		TerrainLayer.draw(c, it, proj, 0.7f, new Paint(Paint.ANTI_ALIAS_FLAG));
		c.restore();
		line.setStyle(Paint.Style.STROKE);
		line.setStrokeWidth(0.6f);
		c.drawRoundRect(box, 6, 6, line);
		// north arrow
		Paint p2 = new Paint(Paint.ANTI_ALIAS_FLAG);
		p2.setColor(0xFF1A1A1A);
		Path n = new Path();
		float nx = box.right - 16, ny = box.top + 8;
		n.moveTo(nx, ny);
		n.lineTo(nx - 5, ny + 18);
		n.lineTo(nx, ny + 14);
		n.lineTo(nx + 5, ny + 18);
		n.close();
		c.drawPath(n, p2);
		bold.setTextSize(8);
		c.drawText("N", nx - 3, ny + 28, bold);
		// scale bar: a round number of metres, about a quarter of the width
		float[] nice = { 20, 50, 100, 200, 250, 500, 1000 };
		float bar = 50;
		for (float v : nice) if (v * s <= W * 0.4f) bar = v;
		float bx = box.left + 10, by = box.bottom - 10;
		p2.setStrokeWidth(1.4f);
		p2.setStyle(Paint.Style.STROKE);
		c.drawLine(bx, by, bx + bar * s, by, p2);
		c.drawLine(bx, by - 3, bx, by + 3, p2);
		c.drawLine(bx + bar * s, by - 3, bx + bar * s, by + 3, p2);
		text.setTextSize(7.5f);
		c.drawText("0", bx - 2, by - 5, text);
		c.drawText((int) bar + " m", bx + bar * s - 10, by - 5, text);
		// --- the figures on the right
		float fx = x + W + 16, fy = y + 2, fw = width - W - 16;
		ParcelData3.Terrain t = it.t;
		double ha = p.hectares();
		List<String[]> rows = new ArrayList<String[]>();
		rows.add(new String[] { Tr.t("Area", "Suprafață"), Double.isNaN(ha) ? "–" : String.format(Locale.US, "%.2f ha", ha).replace('.', ',') });
		rows.add(new String[] { Tr.t("Height difference", "Denivelare"), Tr.t("about %s m", "circa %s m").replace("%s", TerrainLegend.metres(it.range)) });
		rows.add(new String[] { Tr.t("Slope", "Pantă"), t.slopeText() });
		rows.add(new String[] { Tr.t("Falls towards", "Coboară spre"), t.aspectText() });
		rows.add(new String[] { Tr.t("Where water may gather", "Unde se poate aduna apa"), t.lowText() });
		rows.add(new String[] { Tr.t("Source of the data", "Sursa datelor"), Tr.t("estimated from the relief", "estimat din relief") });
		for (String[] r : rows) {
			text.setTextSize(8.5f);
			text.setColor(0xFF555555);
			c.drawText(r[0], fx, fy + 8, text);
			text.setColor(0xFF000000);
			bold.setTextSize(10);
			List<String> ls = wrap(r[1], bold, fw);
			float yy = fy + 21;
			for (String l1 : ls) {
				c.drawText(l1, fx, yy, bold);
				yy += 12;
			}
			fy = yy + 4;
		}
		// --- the legend under the drawing
		y += H + 8;
		Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
		g.setShader(new LinearGradient(x, 0, x + W, 0, new int[] { 0xFF000000 | TerrainLayer.ramp(0), 0xFF000000 | TerrainLayer.ramp(0.5f), 0xFF000000 | TerrainLayer.ramp(1) }, null, Shader.TileMode.CLAMP));
		c.drawRoundRect(new RectF(x, y, x + W, y + 7), 3, 3, g);
		text.setTextSize(8);
		c.drawText(Tr.t("lower ground", "mai jos"), x, y + 17, text);
		String hi = Tr.t("higher", "mai sus") + " · " + TerrainLegend.metres(it.range) + " m";
		c.drawText(hi, x + W - text.measureText(hi), y + 17, text);
		y += 26;
		// water: blue with hatching
		Paint sw = new Paint(Paint.ANTI_ALIAS_FLAG);
		sw.setColor(0xFF2B6CB0);
		c.drawRect(x, y, x + 16, y + 9, sw);
		sw.setColor(0xFFBFD6FA);
		sw.setStrokeWidth(1.2f);
		c.save();
		c.clipRect(x, y, x + 16, y + 9);
		for (float hx = x - 9; hx < x + 16; hx += 4) c.drawLine(hx, y + 9, hx + 9, y, sw);
		c.restore();
		text.setTextSize(8.5f);
		c.drawText(Tr.t("water may gather here (also hatched, for black and white)", "aici se poate aduna apa (și cu hașură, pentru alb-negru)"), x + 22, y + 8, text);
		y += 15;
		Paint ar = new Paint(Paint.ANTI_ALIAS_FLAG);
		ar.setStyle(Paint.Style.STROKE);
		ar.setStrokeWidth(1.2f);
		ar.setColor(0xFF000000);
		c.drawLine(x, y + 5, x + 16, y + 5, ar);
		c.drawLine(x + 11, y + 1, x + 16, y + 5, ar);
		c.drawLine(x + 11, y + 9, x + 16, y + 5, ar);
		c.drawText(Tr.t("the way the ground falls", "încotro coboară terenul"), x + 22, y + 8, text);
		y += 15;
		ar.setColor(0xFF334155);
		c.drawArc(new RectF(x, y, x + 16, y + 10), 205, 130, false, ar);
		String ln = it.step > 0 ? Tr.t("line: %s m of difference", "linie: %s m diferență").replace("%s", TerrainLegend.metres(it.step)) : Tr.t("line: the same height", "linie: aceeași înălțime");
		c.drawText(ln, x + 22, y + 8, text);
		y += 15;
		text.setColor(0xFF555555);
		text.setTextSize(7.5f);
		for (String l1 : wrap(Tr.t("Estimated from the relief: a point about every %s m. Small puddles in a flat field do not show.",
				"Estimat din relief: un punct la circa %s m. Băltirile mici dintr-un câmp plat nu apar.").replace("%s", "" + Math.round(t.cellM)), text, width)) {
			c.drawText(l1, x, y + 7, text);
			y += 9.5f;
		}
		text.setColor(0xFF000000);
		return Math.max(y - y0, 0) + 8;
	}

	private static List<String> wrap(String text, Paint p, float width) {
		List<String> out = new ArrayList<String>();
		StringBuilder cur = new StringBuilder();
		for (String w : text.split(" ")) {
			String test = cur.length() == 0 ? w : cur + " " + w;
			if (p.measureText(test) > width && cur.length() > 0) {
				out.add(cur.toString());
				cur = new StringBuilder(w);
			} else {
				cur = new StringBuilder(test);
			}
		}
		if (cur.length() > 0) out.add(cur.toString());
		return out;
	}
}
