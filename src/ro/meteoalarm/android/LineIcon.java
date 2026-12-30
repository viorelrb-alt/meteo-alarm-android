package ro.meteoalarm.android;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * v5.00 (Viorel's reference picture): plain line icons for the new Settings and the windows,
 * drawn on a 24-unit grid, in one colour.
 */
final class LineIcon extends Drawable {
	private final String name;
	private final int color;
	private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

	LineIcon(String name, int color) {
		this.name = name;
		this.color = color;
	}

	@Override
	public void draw(Canvas c) {
		android.graphics.Rect b = getBounds();
		float s = Math.min(b.width(), b.height()) / 24f;
		c.save();
		c.translate(b.exactCenterX() - 12 * s, b.exactCenterY() - 12 * s);
		c.scale(s, s);
		draw(c, p, name, color);
		c.restore();
	}

	/** Draws icon NAME in a 24×24 box at the origin. */
	static void draw(Canvas c, Paint p, String name, int color) {
		p.setColor(color);
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeWidth(1.8f);
		p.setStrokeCap(Paint.Cap.ROUND);
		p.setStrokeJoin(Paint.Join.ROUND);
		Path h = new Path();
		switch (name) {
		case "map":
			h.moveTo(3, 6); h.lineTo(9, 3.5f); h.lineTo(15, 6); h.lineTo(21, 3.5f); h.lineTo(21, 18); h.lineTo(15, 20.5f); h.lineTo(9, 18); h.lineTo(3, 20.5f); h.close();
			h.moveTo(9, 3.5f); h.lineTo(9, 18); h.moveTo(15, 6); h.lineTo(15, 20.5f);
			break;
		case "farm":
			h.moveTo(4, 20); h.lineTo(20, 20);
			h.moveTo(12, 20); h.lineTo(12, 11);
			h.moveTo(12, 13); h.cubicTo(12, 8, 8, 7, 5, 7); h.cubicTo(5, 11, 8, 13, 12, 13);
			h.moveTo(12, 11); h.cubicTo(12, 6, 16, 4, 19, 4); h.cubicTo(19, 8, 16, 11, 12, 11);
			break;
		case "thermo":
			h.addRoundRect(new RectF(9.5f, 2.5f, 14.5f, 15), 2.5f, 2.5f, Path.Direction.CW);
			c.drawPath(h, p);
			c.drawCircle(12, 18, 3.5f, p);
			h = new Path();
			h.moveTo(12, 8); h.lineTo(12, 16);
			break;
		case "clock":
			c.drawCircle(12, 12, 9, p);
			h.moveTo(12, 7); h.lineTo(12, 12); h.lineTo(15.5f, 14);
			break;
		case "palette":
			h.moveTo(12, 3);
			h.cubicTo(6.5f, 3, 3, 7, 3, 12); h.cubicTo(3, 17, 7, 21, 12, 21);
			h.cubicTo(13.5f, 21, 14, 20, 13.5f, 18.5f); h.cubicTo(13, 17, 14, 15.5f, 15.5f, 15.5f);
			h.lineTo(17.5f, 15.5f); h.cubicTo(19.5f, 15.5f, 21, 14, 21, 12); h.cubicTo(21, 7, 17, 3, 12, 3);
			c.drawPath(h, p);
			p.setStyle(Paint.Style.FILL);
			c.drawCircle(7.5f, 11.5f, 1.3f, p);
			c.drawCircle(10, 7.5f, 1.3f, p);
			c.drawCircle(14.5f, 7.5f, 1.3f, p);
			c.drawCircle(17, 11, 1.3f, p);
			return;
		case "globe":
			c.drawCircle(12, 12, 9, p);
			h.moveTo(3, 12); h.lineTo(21, 12);
			h.addOval(new RectF(8, 3, 16, 21), Path.Direction.CW);
			break;
		case "locate":
			c.drawCircle(12, 12, 6.5f, p);
			p.setStyle(Paint.Style.FILL);
			c.drawCircle(12, 12, 2.2f, p);
			p.setStyle(Paint.Style.STROKE);
			h.moveTo(12, 2); h.lineTo(12, 5.5f); h.moveTo(12, 18.5f); h.lineTo(12, 22);
			h.moveTo(2, 12); h.lineTo(5.5f, 12); h.moveTo(18.5f, 12); h.lineTo(22, 12);
			break;
		case "quake":
			h.moveTo(2, 12); h.lineTo(6, 12); h.lineTo(8, 8); h.lineTo(11, 17); h.lineTo(14, 5); h.lineTo(16.5f, 14); h.lineTo(18, 12); h.lineTo(22, 12);
			break;
		case "quakes":
			// v2.046 (Viorel): something typical of earthquakes: a cracked house on shaking ground.
			h.moveTo(4.5f, 10.5f); h.lineTo(12, 4); h.lineTo(19.5f, 10.5f);
			h.moveTo(6.5f, 9); h.lineTo(6.5f, 17.5f); h.lineTo(17.5f, 17.5f); h.lineTo(17.5f, 9);
			h.moveTo(12.5f, 6.5f); h.lineTo(10.5f, 10); h.lineTo(13.5f, 12.5f); h.lineTo(11, 17.5f);
			h.moveTo(2, 21); h.lineTo(7, 21); h.lineTo(9, 19.5f); h.lineTo(11, 22); h.lineTo(13, 19.5f); h.lineTo(15, 22); h.lineTo(17, 21); h.lineTo(22, 21);
			h.moveTo(2.5f, 11.5f); h.lineTo(2.5f, 16); h.moveTo(21.5f, 11.5f); h.lineTo(21.5f, 16);
			break;
		case "list":
			for (int i = 0; i < 3; i++) {
				float y = 7 + i * 5;
				h.moveTo(9, y); h.lineTo(20, y);
				c.drawPoint(4.5f, y, p);
			}
			p.setStrokeWidth(2.6f);
			for (int i = 0; i < 3; i++) c.drawPoint(4.5f, 7 + i * 5, p);
			p.setStrokeWidth(1.8f);
			break;
		case "tornado":
			h.moveTo(3, 5); h.lineTo(21, 5); h.moveTo(5, 9); h.lineTo(19, 9); h.moveTo(7.5f, 13); h.lineTo(16, 13); h.moveTo(10, 17); h.lineTo(14, 17); h.moveTo(11.5f, 20.5f); h.lineTo(12.5f, 20.5f);
			break;
		case "alert":
			h.moveTo(12, 9); h.lineTo(12, 3); h.moveTo(12, 9); h.lineTo(7, 20); h.moveTo(12, 9); h.lineTo(17, 20); h.moveTo(12, 9); h.lineTo(12, 18);
			h.moveTo(5, 8); h.lineTo(8, 9.5f); h.moveTo(19, 8); h.lineTo(16, 9.5f); h.moveTo(4, 14); h.lineTo(7, 13.5f); h.moveTo(20, 14); h.lineTo(17, 13.5f);
			break;
		case "bell":
			h.moveTo(6, 16); h.lineTo(6, 11); h.cubicTo(6, 7, 8.5f, 4.5f, 12, 4.5f); h.cubicTo(15.5f, 4.5f, 18, 7, 18, 11); h.lineTo(18, 16); h.lineTo(19.5f, 17.5f); h.lineTo(4.5f, 17.5f); h.close();
			h.moveTo(10, 20.5f); h.lineTo(14, 20.5f);
			break;
		case "moon":
			h.moveTo(20, 14.5f); h.cubicTo(18.5f, 15.3f, 17, 15.6f, 15.5f, 15.6f); h.cubicTo(11, 15.6f, 8.4f, 13, 8.4f, 8.5f); h.cubicTo(8.4f, 7, 8.7f, 5.5f, 9.5f, 4);
			h.cubicTo(5.8f, 5.2f, 3.5f, 8.5f, 3.5f, 12.2f); h.cubicTo(3.5f, 17, 7.2f, 20.5f, 12, 20.5f); h.cubicTo(15.7f, 20.5f, 18.8f, 18.2f, 20, 14.5f); h.close();
			break;
		case "sun":
			c.drawCircle(12, 12, 4, p);
			for (int i = 0; i < 8; i++) {
				double a = Math.PI / 4 * i;
				h.moveTo(12 + 7 * (float) Math.cos(a), 12 + 7 * (float) Math.sin(a));
				h.lineTo(12 + 9.5f * (float) Math.cos(a), 12 + 9.5f * (float) Math.sin(a));
			}
			break;
		case "flask":
			h.moveTo(9.5f, 3); h.lineTo(14.5f, 3); h.moveTo(10, 3); h.lineTo(10, 9); h.lineTo(4.5f, 19); h.cubicTo(4, 20, 4.5f, 21, 5.5f, 21); h.lineTo(18.5f, 21);
			h.cubicTo(19.5f, 21, 20, 20, 19.5f, 19); h.lineTo(14, 9); h.lineTo(14, 3);
			h.moveTo(7.5f, 15); h.lineTo(16.5f, 15);
			break;
		case "widget":
			h.addRoundRect(new RectF(3.5f, 3.5f, 11, 11), 2.2f, 2.2f, Path.Direction.CW);
			h.addRoundRect(new RectF(13, 3.5f, 20.5f, 11), 2.2f, 2.2f, Path.Direction.CW);
			h.addRoundRect(new RectF(3.5f, 13, 20.5f, 20.5f), 2.2f, 2.2f, Path.Direction.CW);
			break;
		case "download":
			h.moveTo(12, 3); h.lineTo(12, 15); h.moveTo(7, 10); h.lineTo(12, 15); h.lineTo(17, 10);
			h.moveTo(4, 17); h.lineTo(4, 20); h.lineTo(20, 20); h.lineTo(20, 17);
			break;
		case "upload":
			h.moveTo(12, 15); h.lineTo(12, 3); h.moveTo(7, 8); h.lineTo(12, 3); h.lineTo(17, 8);
			h.moveTo(4, 17); h.lineTo(4, 20); h.lineTo(20, 20); h.lineTo(20, 17);
			break;
		case "transfer": // Viorel 30.12: export / import = a phone with two arrows
			h.addRoundRect(new RectF(2, 2, 13, 22), 2.5f, 2.5f, Path.Direction.CW);
			h.moveTo(6.5f, 18.5f); h.lineTo(8.5f, 18.5f);
			h.moveTo(16, 9); h.lineTo(22, 9); h.moveTo(20, 7); h.lineTo(22, 9); h.lineTo(20, 11);
			h.moveTo(22, 15); h.lineTo(16, 15); h.moveTo(18, 13); h.lineTo(16, 15); h.lineTo(18, 17);
			break;
		case "shield": // v2.280 (Viorel 01.12): Permissions, a shield with a tick
			h.moveTo(12, 2.8f); h.lineTo(19.5f, 5.8f); h.lineTo(19.5f, 11); h.cubicTo(19.5f, 15.8f, 16.4f, 19.4f, 12, 21.2f); h.cubicTo(7.6f, 19.4f, 4.5f, 15.8f, 4.5f, 11); h.lineTo(4.5f, 5.8f); h.close();
			h.moveTo(8.6f, 12); h.lineTo(11, 14.4f); h.lineTo(15.6f, 9.6f);
			break;
		case "log":
			h.addRoundRect(new RectF(5, 3, 19, 21), 2.5f, 2.5f, Path.Direction.CW);
			h.moveTo(8.5f, 8); h.lineTo(15.5f, 8); h.moveTo(8.5f, 12); h.lineTo(15.5f, 12); h.moveTo(8.5f, 16); h.lineTo(13, 16);
			break;
		case "sync":
			h.addArc(new RectF(4, 4, 20, 20), 200, 130);
			h.moveTo(18.5f, 3.5f); h.lineTo(19.2f, 8.4f); h.lineTo(14.4f, 8.6f);
			h.addArc(new RectF(4, 4, 20, 20), 20, 130);
			h.moveTo(5.5f, 20.5f); h.lineTo(4.8f, 15.6f); h.lineTo(9.6f, 15.4f);
			break;
		case "plane":
			h.moveTo(21, 3); h.lineTo(3, 10.5f); h.lineTo(10, 13.5f); h.lineTo(13.5f, 21); h.close();
			h.moveTo(21, 3); h.lineTo(10, 13.5f);
			break;
		case "help":
			c.drawCircle(12, 12, 9, p);
			h.moveTo(9.3f, 9.3f); h.cubicTo(9.6f, 7.8f, 10.7f, 7, 12, 7); h.cubicTo(13.6f, 7, 14.8f, 8.1f, 14.8f, 9.5f); h.cubicTo(14.8f, 11.5f, 12, 11.6f, 12, 13.8f);
			c.drawPath(h, p);
			p.setStyle(Paint.Style.FILL);
			c.drawCircle(12, 16.9f, 1.15f, p);
			return;
		case "info":
			c.drawCircle(12, 12, 9, p);
			h.moveTo(12, 11); h.lineTo(12, 16.5f);
			c.drawPath(h, p);
			p.setStyle(Paint.Style.FILL);
			c.drawCircle(12, 7.6f, 1.15f, p);
			return;
		case "star":
		case "star-off":
			for (int i = 0; i < 10; i++) {
				double a = -Math.PI / 2 + Math.PI / 5 * i;
				float r = i % 2 == 0 ? 9.5f : 4.2f, x = 12 + r * (float) Math.cos(a), y = 12.8f + r * (float) Math.sin(a);
				if (i == 0) h.moveTo(x, y);
				else h.lineTo(x, y);
			}
			h.close();
			if (name.equals("star")) p.setStyle(Paint.Style.FILL_AND_STROKE);
			break;
		case "chevron":
			h.moveTo(9, 5.5f); h.lineTo(15.5f, 12); h.lineTo(9, 18.5f);
			break;
		case "parents":
			h.addCircle(7, 7.5f, 2.6f, Path.Direction.CW); h.addCircle(17, 7.5f, 2.6f, Path.Direction.CW);
			h.moveTo(3, 20); h.lineTo(3, 18); h.cubicTo(3, 15.5f, 5, 14, 7, 14); h.cubicTo(9, 14, 11, 15.5f, 11, 18); h.lineTo(11, 20);
			h.moveTo(13, 20); h.lineTo(13, 18); h.cubicTo(13, 15.5f, 15, 14, 17, 14); h.cubicTo(19, 14, 21, 15.5f, 21, 18); h.lineTo(21, 20);
			break;
		case "work":
			h.addRoundRect(new RectF(3, 8, 21, 20), 2, 2, Path.Direction.CW);
			h.moveTo(9, 8); h.lineTo(9, 6); h.cubicTo(9, 5.4f, 9.4f, 5, 10, 5); h.lineTo(14, 5); h.cubicTo(14.6f, 5, 15, 5.4f, 15, 6); h.lineTo(15, 8);
			h.moveTo(3, 13.5f); h.lineTo(21, 13.5f);
			break;
		case "school":
			h.moveTo(2, 9); h.lineTo(12, 4); h.lineTo(22, 9); h.lineTo(12, 14); h.close();
			h.moveTo(6, 11.5f); h.lineTo(6, 16); h.cubicTo(6, 17.5f, 9, 19, 12, 19); h.cubicTo(15, 19, 18, 17.5f, 18, 16); h.lineTo(18, 11.5f);
			h.moveTo(22, 9); h.lineTo(22, 14.5f);
			break;
		case "cabin":
			h.moveTo(2.5f, 12); h.lineTo(12, 4.5f); h.lineTo(21.5f, 12);
			h.moveTo(5.5f, 10.5f); h.lineTo(5.5f, 20); h.lineTo(18.5f, 20); h.lineTo(18.5f, 10.5f);
			h.moveTo(5.5f, 14); h.lineTo(18.5f, 14); h.moveTo(5.5f, 17); h.lineTo(18.5f, 17);
			h.moveTo(16, 8.5f); h.lineTo(16, 5); h.lineTo(18, 5); h.lineTo(18, 10);
			break;
		case "mountain":
			// v3.027: a peak with a fir beside it (the plain mountain is the icon of "Terenul")
			h.moveTo(2, 20); h.lineTo(8.5f, 7.5f); h.lineTo(15, 20);
			h.moveTo(5.5f, 13); h.lineTo(8.5f, 15f); h.lineTo(11, 12.5f);
			h.moveTo(19, 20); h.lineTo(19, 17.5f);
			h.moveTo(19, 7.5f); h.lineTo(16.2f, 12.5f); h.lineTo(17.4f, 12.5f); h.lineTo(15.6f, 17.5f); h.lineTo(22.4f, 17.5f); h.lineTo(20.6f, 12.5f); h.lineTo(21.8f, 12.5f); h.close();
			break;
		case "sea":
			for (int wy = 0; wy < 3; wy++) {
				float yy = 7.5f + wy * 5;
				h.moveTo(3, yy); h.quadTo(5.25f, yy - 3, 7.5f, yy); h.quadTo(9.75f, yy + 3, 12, yy); h.quadTo(14.25f, yy - 3, 16.5f, yy); h.quadTo(18.75f, yy + 3, 21, yy);
			}
			break;
		case "garden":
			h.moveTo(12, 21); h.lineTo(12, 13.5f);
			h.moveTo(12, 18); h.cubicTo(12, 15.5f, 9.5f, 14.5f, 7, 14.5f); h.cubicTo(7, 17, 9, 18, 12, 18);
			for (int pt = 0; pt < 5; pt++) {
				double an = -Math.PI / 2 + pt * 2 * Math.PI / 5;
				h.addCircle(12 + 3.5f * (float) Math.cos(an), 8.5f + 3.5f * (float) Math.sin(an), 2.2f, Path.Direction.CW);
			}
			break;
		case "heart":
			h.moveTo(12, 20); h.cubicTo(5, 14.5f, 3, 11, 3, 8.2f); h.cubicTo(3, 5.8f, 4.8f, 4, 7.2f, 4); h.cubicTo(9.2f, 4, 11, 5, 12, 6.8f);
			h.cubicTo(13, 5, 14.8f, 4, 16.8f, 4); h.cubicTo(19.2f, 4, 21, 5.8f, 21, 8.2f); h.cubicTo(21, 11, 19, 14.5f, 12, 20); h.close();
			break;
		case "flag":
			h.moveTo(5.5f, 21); h.lineTo(5.5f, 3.5f);
			h.moveTo(5.5f, 4.5f); h.lineTo(18.5f, 4.5f); h.lineTo(15, 8.75f); h.lineTo(18.5f, 13); h.lineTo(5.5f, 13);
			break;
		case "pin": // v3.013: "Coordinates"
			h.moveTo(12, 21);
			h.cubicTo(12, 21, 6, 15.4f, 6, 10);
			h.cubicTo(6, 6.7f, 8.7f, 4, 12, 4);
			h.cubicTo(15.3f, 4, 18, 6.7f, 18, 10);
			h.cubicTo(18, 15.4f, 12, 21, 12, 21);
			h.addCircle(12, 10, 2.2f, Path.Direction.CW);
			break;
		case "chev-down": // v2.210: the hidden list of the starred towns
			h.moveTo(5.5f, 9); h.lineTo(12, 15.5f); h.lineTo(18.5f, 9);
			break;
		case "chev-up":
			h.moveTo(5.5f, 15); h.lineTo(12, 8.5f); h.lineTo(18.5f, 15);
			break;
		case "plus":
			h.moveTo(12, 5); h.lineTo(12, 19); h.moveTo(5, 12); h.lineTo(19, 12);
			break;
		case "screen":
			h.addRoundRect(new RectF(6.5f, 2.5f, 17.5f, 21.5f), 2.5f, 2.5f, Path.Direction.CW);
			h.moveTo(10.5f, 18.5f); h.lineTo(13.5f, 18.5f);
			break;
		case "cols": // v2.190: two columns
			h.addRoundRect(new RectF(3, 4, 11, 20), 2, 2, Path.Direction.CW);
			h.addRoundRect(new RectF(13, 4, 21, 20), 2, 2, Path.Direction.CW);
			break;
		case "tour": // v3.023.03 (Viorel 28.12): a graduation cap (the compass is Navigation's)
			poly(h, 2, 9, 12, 4.5f, 22, 9, 12, 13.5f); h.close();
			h.moveTo(6.5f, 11.5f); h.lineTo(6.5f, 16.5f); h.cubicTo(9, 19.5f, 15, 19.5f, 17.5f, 16.5f); h.lineTo(17.5f, 11.5f);
			poly(h, 22, 9, 22, 15);
			break;
		case "book": // v3.031 (30.12): the farmer's guide, the robot (the guide is now a robot): a straw hat, a head, two eyes and a smile
			h.moveTo(7.5f, 9); h.cubicTo(7.5f, 4.5f, 16.5f, 4.5f, 16.5f, 9);
			poly(h, 3.5f, 9.5f, 20.5f, 9.5f);
			h.addRoundRect(new RectF(5.5f, 11, 18.5f, 20.5f), 3.5f, 3.5f, Path.Direction.CW);
			poly(h, 9.5f, 14.2f, 9.5f, 15); poly(h, 14.5f, 14.2f, 14.5f, 15);
			h.moveTo(9.5f, 17.2f); h.quadTo(12, 19, 14.5f, 17.2f);
			break;
		case "houses": // v2.211: the towns (two houses, as the main screen's Towns button)
			h.moveTo(10.5f, 8.5f); h.lineTo(15.5f, 4); h.lineTo(21.5f, 9.5f);
			h.moveTo(20, 8.5f); h.lineTo(20, 20); h.lineTo(14, 20);
			h.moveTo(2.5f, 13.5f); h.lineTo(8, 8.5f); h.lineTo(13.5f, 13.5f);
			h.moveTo(4, 12.5f); h.lineTo(4, 20); h.lineTo(12, 20); h.lineTo(12, 12.5f);
			h.moveTo(7, 20); h.lineTo(7, 16); h.lineTo(9, 16); h.lineTo(9, 20);
			break;
		case "parcel":
			h.moveTo(3, 8); h.lineTo(12, 4); h.lineTo(21, 8); h.lineTo(12, 12); h.close();
			h.moveTo(3, 12.5f); h.lineTo(12, 16.5f); h.lineTo(21, 12.5f);
			h.moveTo(3, 17); h.lineTo(12, 21); h.lineTo(21, 17);
			break;
		// v3.023.03 (Viorel 28.12): functions that are different get different icons.
		case "f3": // Fermier 3.0: the plant with a star
			poly(h, 10, 21, 10, 13);
			h.moveTo(10, 14.5f); h.cubicTo(10, 11, 7.5f, 9.5f, 4, 9.5f); h.cubicTo(4, 13, 6.5f, 14.5f, 10, 14.5f);
			h.moveTo(10, 13); h.cubicTo(10, 10, 12, 8, 15, 8); h.cubicTo(15, 11.5f, 13, 13, 10, 13);
			poly(h, 4, 21, 18, 21);
			h.moveTo(18, 2.5f); h.cubicTo(18.4f, 5.2f, 19.3f, 6.1f, 22, 6.5f); h.cubicTo(19.3f, 6.9f, 18.4f, 7.8f, 18, 10.5f);
			h.cubicTo(17.6f, 7.8f, 16.7f, 6.9f, 14, 6.5f); h.cubicTo(16.7f, 6.1f, 17.6f, 5.2f, 18, 2.5f);
			break;
		case "crops": // the parcel's crops: a plant on a field
			poly(h, 12, 11, 21, 15.5f, 12, 20, 3, 15.5f); h.close();
			poly(h, 12, 15, 12, 8);
			h.moveTo(12, 10); h.cubicTo(12, 7, 10, 5, 7, 5); h.cubicTo(7, 8, 9, 10, 12, 10);
			h.moveTo(12, 8); h.cubicTo(12, 5, 14, 3, 17, 3); h.cubicTo(17, 6, 15, 8, 12, 8);
			break;
		case "seed": // sown: seeds falling into the furrow
			poly(h, 3, 20, 8, 20); h.moveTo(8, 20); h.cubicTo(9.5f, 17, 14.5f, 17, 16, 20); poly(h, 16, 20, 21, 20);
			poly(h, 12, 11, 12, 15); poly(h, 9.8f, 13, 12, 15.2f, 14.2f, 13);
			h.addOval(new RectF(6.2f, 3.5f, 9.4f, 8), Path.Direction.CW);
			h.addOval(new RectF(14.6f, 3.5f, 17.8f, 8), Path.Direction.CW);
			h.addOval(new RectF(10.4f, 2.5f, 13.6f, 7), Path.Direction.CW);
			break;
		case "phase": // a phase seen: a stem with its stages
			poly(h, 12, 21, 12, 4); poly(h, 12, 18, 7, 15); poly(h, 12, 13, 17, 9.5f); poly(h, 6, 21, 18, 21);
			h.addCircle(12, 3.5f, 1.4f, Path.Direction.CW); h.addCircle(6, 14.5f, 1.6f, Path.Direction.CW); h.addCircle(18, 8.8f, 1.6f, Path.Direction.CW);
			break;
		case "wheat":
		case "lost": // crop lost: the ear, crossed out
			poly(h, 12, 21, 12, 5);
			for (int i = 0; i < 3; i++) {
				float y = 7 + i * 4;
				h.moveTo(12, y + 3); h.cubicTo(9, y + 3, 8, y + 1, 8, y - 1); h.cubicTo(10.5f, y - 1, 12, y + 1, 12, y + 3);
				h.moveTo(12, y + 3); h.cubicTo(15, y + 3, 16, y + 1, 16, y - 1); h.cubicTo(13.5f, y - 1, 12, y + 1, 12, y + 3);
			}
			if (name.equals("lost")) poly(h, 3.5f, 20.5f, 20.5f, 3.5f);
			break;
		case "memo": // a note on a parcel: a sheet with a folded corner
			poly(h, 4, 4, 20, 4, 20, 14, 14, 20, 4, 20); h.close();
			poly(h, 20, 14, 14, 14, 14, 20); poly(h, 8, 9, 16, 9); poly(h, 8, 13, 11, 13);
			break;
		case "history":
			h.addArc(new RectF(4, 4, 20, 20), 215, 320);
			poly(h, 3.2f, 4.5f, 5.3f, 8.2f, 9.2f, 7.2f); poly(h, 12, 8, 12, 12.3f, 15, 14);
			break;
		case "parcelscreen":
			h.addRoundRect(new RectF(5, 2.5f, 19, 21.5f), 2.5f, 2.5f, Path.Direction.CW);
			poly(h, 8, 9, 12, 7, 16, 9, 12, 11); h.close();
			poly(h, 8, 14, 16, 14); poly(h, 8, 17.5f, 13, 17.5f);
			break;
		case "signal": // the operational status: a traffic light
			h.addRoundRect(new RectF(7, 2.5f, 17, 19), 3, 3, Path.Direction.CW);
			h.addCircle(12, 6.5f, 1.7f, Path.Direction.CW); h.addCircle(12, 10.8f, 1.7f, Path.Direction.CW); h.addCircle(12, 15.1f, 1.7f, Path.Direction.CW);
			poly(h, 12, 19, 12, 22);
			break;
		case "pdf":
			poly(h, 6, 3, 14, 3, 19, 8, 19, 21, 5, 21, 5, 4); h.close();
			poly(h, 14, 3, 14, 8, 19, 8);
			c.drawPath(h, p);
			p.setStyle(Paint.Style.FILL);
			p.setTextSize(6.2f);
			p.setFakeBoldText(true);
			p.setTextAlign(Paint.Align.CENTER);
			c.drawText("PDF", 12, 17, p);
			p.setFakeBoldText(false);
			return;
		case "scale":
			poly(h, 3, 9, 3, 15); poly(h, 3, 12, 21, 12); poly(h, 21, 9, 21, 15); poly(h, 9, 10, 9, 14); poly(h, 15, 10, 15, 14);
			break;
		case "outline": // the parcel's outline, split
			poly(h, 4, 7, 15, 3.5f, 20.5f, 15, 7, 20.5f); h.close();
			poly(h, 9.5f, 8, 10.5f, 10.5f); poly(h, 11.5f, 13, 12.5f, 15.5f);
			c.drawPath(h, p);
			p.setStyle(Paint.Style.FILL);
			c.drawCircle(4, 7, 2, p); c.drawCircle(15, 3.5f, 2, p); c.drawCircle(20.5f, 15, 2, p); c.drawCircle(7, 20.5f, 2, p);
			return;
		case "coords": // a point between two axes
			poly(h, 4, 3, 4, 20, 21, 20); poly(h, 14, 20, 14, 17); poly(h, 14, 14, 14, 12.5f); poly(h, 4, 9, 7, 9); poly(h, 10, 9, 11, 9);
			h.addCircle(14, 9, 2.6f, Path.Direction.CW);
			c.drawPath(h, p);
			p.setStyle(Paint.Style.FILL);
			c.drawCircle(14, 9, 1.1f, p);
			return;
		case "disease": // a leaf with "!"
			h.moveTo(4, 19); h.cubicTo(3, 9, 9, 3.5f, 20, 4); h.cubicTo(20.5f, 15, 14, 21, 4, 19); h.close();
			poly(h, 12, 8.5f, 12, 13);
			c.drawPath(h, p);
			p.setStyle(Paint.Style.FILL);
			c.drawCircle(12, 16, 1.3f, p);
			return;
		case "hourglass": // the pre-harvest interval
			poly(h, 6, 3, 18, 3); poly(h, 6, 21, 18, 21);
			h.moveTo(8, 3); h.cubicTo(8, 8, 12, 10, 12, 12); h.cubicTo(12, 14, 8, 16, 8, 21);
			h.moveTo(16, 3); h.cubicTo(16, 8, 12, 10, 12, 12); h.cubicTo(12, 14, 16, 16, 16, 21);
			poly(h, 10, 18.5f, 14, 18.5f);
			break;
		case "icontheme": // an app's tile with a cloud
			h.addRoundRect(new RectF(3, 3, 21, 21), 5, 5, Path.Direction.CW);
			h.moveTo(8.5f, 16.5f); h.cubicTo(5.5f, 16.5f, 5.8f, 12.3f, 8.8f, 12.6f); h.cubicTo(9.3f, 9.2f, 14.4f, 9.2f, 15, 12.3f); h.cubicTo(18.4f, 11.8f, 18.8f, 16.5f, 15.8f, 16.5f); h.close();
			h.addCircle(16, 8, 1.4f, Path.Direction.CW);
			break;
		case "night": // the night clock: a clock and a crescent
			h.addCircle(10, 13.5f, 7.5f, Path.Direction.CW);
			poly(h, 10, 9.5f, 10, 13.5f, 13, 13.5f);
			h.moveTo(18.5f, 2.5f); h.cubicTo(16, 4.5f, 17.5f, 9, 21.8f, 8); h.cubicTo(20, 10.8f, 15.8f, 9.8f, 15.3f, 6.5f); h.cubicTo(15, 4.3f, 16.5f, 2.7f, 18.5f, 2.5f); h.close();
			break;
		case "mainscreen": // a phone with the weather on it
			h.addRoundRect(new RectF(6, 2.5f, 18, 21.5f), 2.5f, 2.5f, Path.Direction.CW);
			h.addCircle(12, 9, 2.6f, Path.Direction.CW);
			poly(h, 9, 15, 15, 15); poly(h, 9, 18, 13, 18);
			break;
		case "5days": // a calendar page with a sun
			h.addRoundRect(new RectF(3.5f, 5, 20.5f, 20.5f), 2.5f, 2.5f, Path.Direction.CW);
			poly(h, 3.5f, 9.5f, 20.5f, 9.5f); poly(h, 8, 3, 8, 6.5f); poly(h, 16, 3, 16, 6.5f);
			h.addCircle(12, 15, 2.3f, Path.Direction.CW);
			rays(h, 12, 15, 3.6f, 4.4f);
			break;
		case "besthours": // a sun with a clock in it
			h.addCircle(12, 12, 6, Path.Direction.CW);
			poly(h, 12, 9, 12, 12, 14.3f, 13.3f);
			rays(h, 12, 12, 8.6f, 10.3f);
			break;
		case "townlist": // the lists of towns: a pin and lines
			h.moveTo(7, 13); h.cubicTo(7, 13, 3, 9.3f, 3, 6.5f); h.cubicTo(3, 1.5f, 11, 1.5f, 11, 6.5f); h.cubicTo(11, 9.3f, 7, 13, 7, 13);
			h.addCircle(7, 6.5f, 1.3f, Path.Direction.CW);
			poly(h, 14, 5, 21, 5); poly(h, 14, 10, 21, 10); poly(h, 3, 16, 21, 16); poly(h, 3, 21, 21, 21);
			break;
		case "countries": // a globe and a pin
			h.addCircle(9, 9, 6.2f, Path.Direction.CW);
			poly(h, 2.8f, 9, 15.2f, 9);
			h.addOval(new RectF(6, 2.8f, 12, 15.2f), Path.Direction.CW);
			h.moveTo(17.5f, 22); h.cubicTo(17.5f, 22, 13.5f, 18.3f, 13.5f, 15.5f); h.cubicTo(13.5f, 10.5f, 21.5f, 10.5f, 21.5f, 15.5f); h.cubicTo(21.5f, 18.3f, 17.5f, 22, 17.5f, 22);
			h.addCircle(17.5f, 15.5f, 1.1f, Path.Direction.CW);
			break;
		case "offmap": // a map with a download arrow
			poly(h, 3, 6, 9, 3.5f, 15, 6, 21, 3.5f, 21, 10); poly(h, 3, 6, 3, 20.5f, 9, 18, 11, 19); poly(h, 9, 3.5f, 9, 18);
			poly(h, 17, 11, 17, 20.5f); poly(h, 13.5f, 17, 17, 20.5f, 20.5f, 17);
			break;
		case "background": // runs in the background: a battery with "play"
			h.addRoundRect(new RectF(2.5f, 7, 19, 17), 2.5f, 2.5f, Path.Direction.CW);
			poly(h, 21.5f, 10.5f, 21.5f, 13.5f); poly(h, 9, 9.5f, 14, 12, 9, 14.5f); h.close();
			break;
		case "blocker": // the phone that stops an install
			h.addRoundRect(new RectF(4, 2.5f, 15, 21.5f), 2.5f, 2.5f, Path.Direction.CW);
			poly(h, 8, 18.5f, 11, 18.5f);
			h.addCircle(16.5f, 13, 5, Path.Direction.CW);
			poly(h, 13, 16.5f, 20, 9.5f);
			break;
		// v3.025.01 (Viorel 28.12): the full audit: "What's new" and two Help cards showed one icon for different functions.
		case "icons": // the app's icons: four different shapes
			h.addCircle(7, 7, 3.8f, Path.Direction.CW);
			h.addRoundRect(new RectF(13.5f, 3.2f, 20.8f, 10.5f), 1.2f, 1.2f, Path.Direction.CW);
			poly(h, 7, 13.5f, 11, 20.5f, 3, 20.5f); h.close();
			poly(h, 17, 13, 21, 17, 17, 21, 13, 17); h.close();
			break;
		case "pointhere": // a corner put where you stand: a standing person and the point
			h.addCircle(8, 5, 2.3f, Path.Direction.CW);
			poly(h, 8, 8.5f, 8, 15); poly(h, 4.5f, 11.5f, 11.5f, 11.5f); poly(h, 5.5f, 21, 8, 15, 10.5f, 21);
			h.addCircle(17.5f, 18, 3, Path.Direction.CW);
			poly(h, 17.5f, 13, 17.5f, 15); poly(h, 21, 18, 22.5f, 18);
			break;
		case "compact": // folded boxes: a row with two arrows pressing it
			h.addRoundRect(new RectF(3, 9.5f, 21, 14.5f), 2, 2, Path.Direction.CW);
			poly(h, 12, 2.5f, 12, 7); poly(h, 9, 4.5f, 12, 7.3f, 15, 4.5f);
			poly(h, 12, 21.5f, 12, 17); poly(h, 9, 19.5f, 12, 16.7f, 15, 19.5f);
			break;
		case "mapbtns": // the buttons on a map: a frame with three dots at the right
			h.addRoundRect(new RectF(2.5f, 4, 21.5f, 20), 2.5f, 2.5f, Path.Direction.CW);
			h.addCircle(17.5f, 8, 1.3f, Path.Direction.CW); h.addCircle(17.5f, 12, 1.3f, Path.Direction.CW); h.addCircle(17.5f, 16, 1.3f, Path.Direction.CW);
			poly(h, 6, 9, 11, 9);
			break;
		case "ticklist": // choosing from a list: ticked rows
			poly(h, 3, 6, 4.8f, 7.8f, 8, 4.5f); poly(h, 3, 12.5f, 4.8f, 14.3f, 8, 11);
			h.addRoundRect(new RectF(3, 17.5f, 7, 21.5f), 1, 1, Path.Direction.CW);
			poly(h, 11, 6.5f, 21, 6.5f); poly(h, 11, 13, 21, 13); poly(h, 11, 19.5f, 21, 19.5f);
			break;
		case "reminder": // a reminder: an alarm clock
			h.addCircle(12, 13.5f, 7, Path.Direction.CW);
			poly(h, 12, 10, 12, 13.5f, 14.5f, 15);
			poly(h, 3, 7, 7, 3.5f); poly(h, 21, 7, 17, 3.5f);
			poly(h, 7, 19, 5.5f, 21.5f); poly(h, 17, 19, 18.5f, 21.5f);
			break;
		case "reserve": // the water left in the soil: a drop over the ground's layers
			h.moveTo(12, 2.5f); h.cubicTo(9.5f, 6, 8, 8, 8, 10); h.cubicTo(8, 15, 16, 15, 16, 10); h.cubicTo(16, 8, 14.5f, 6, 12, 2.5f);
			poly(h, 3, 17, 21, 17); poly(h, 5, 21, 19, 21);
			break;
		case "trail": // my trail: points one after another
			h.addCircle(4.5f, 19.5f, 1.5f, Path.Direction.CW); h.addCircle(10, 17, 1.5f, Path.Direction.CW);
			h.addCircle(10.5f, 11, 1.5f, Path.Direction.CW); h.addCircle(15.5f, 8, 1.5f, Path.Direction.CW);
			h.addCircle(19.5f, 4, 2, Path.Direction.CW);
			break;
		case "goback": // the guided return: a U-turn arrow
			h.moveTo(17, 21); h.lineTo(17, 10); h.cubicTo(17, 3, 7, 3, 7, 10); h.lineTo(7, 17);
			poly(h, 3.5f, 13.5f, 7, 17.5f, 10.5f, 13.5f);
			break;
		case "news": // What's new: a megaphone
			poly(h, 3, 10, 7, 10, 17, 4.5f, 17, 18.5f, 7, 13.5f, 3, 13.5f); h.close();
			poly(h, 7, 14, 8.5f, 20, 11.5f, 20, 10.5f, 15);
			poly(h, 20, 9.5f, 20, 13.5f);
			break;
		case "parceldata": // the parcel's data: a parcel's outline and lines
			poly(h, 3, 4, 13, 3, 11, 11, 3, 12); h.close();
			poly(h, 15, 6, 21, 6); poly(h, 15, 10, 21, 10); poly(h, 4, 16, 21, 16); poly(h, 4, 20, 16, 20);
			break;
		case "footbar": // the bottom buttons: a screen's lower edge with a capsule of three
			h.moveTo(3, 4); h.lineTo(3, 18); h.quadTo(3, 21, 6, 21); h.lineTo(18, 21); h.quadTo(21, 21, 21, 18); h.lineTo(21, 4);
			h.addRoundRect(new RectF(5.5f, 12.5f, 18.5f, 18), 2.7f, 2.7f, Path.Direction.CW);
			h.addCircle(9, 15.25f, 0.5f, Path.Direction.CW); h.addCircle(12, 15.25f, 0.5f, Path.Direction.CW); h.addCircle(15, 15.25f, 0.5f, Path.Direction.CW);
			break;
		case "names": // the buttons' names: a button with its label under it
			h.addCircle(12, 7.5f, 5, Path.Direction.CW);
			h.addRoundRect(new RectF(3, 15.5f, 21, 21), 2.5f, 2.5f, Path.Direction.CW);
			poly(h, 7, 18.25f, 17, 18.25f);
			break;
		default:
			c.drawCircle(12, 12, 8, p);
			return;
		}
		c.drawPath(h, p);
	}

	/** Lines through the points X, Y, X, Y… */
	private static void poly(Path h, float... v) {
		h.moveTo(v[0], v[1]);
		for (int i = 2; i + 1 < v.length; i += 2) h.lineTo(v[i], v[i + 1]);
	}

	/** Eight rays around CX, CY, from radius R0 to R1. */
	private static void rays(Path h, float cx, float cy, float r0, float r1) {
		for (int i = 0; i < 8; i++) {
			float x = (float) Math.cos(Math.PI / 4 * i), y = (float) Math.sin(Math.PI / 4 * i);
			poly(h, cx + r0 * x, cy + r0 * y, cx + r1 * x, cy + r1 * y);
		}
	}

	@Override
	public void setAlpha(int a) {
	}

	@Override
	public void setColorFilter(ColorFilter f) {
	}

	@Override
	public int getOpacity() {
		return PixelFormat.TRANSLUCENT;
	}
}
