package ro.meteoalarm.android;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** v3.027: the parcel's own shape drawn faintly behind a card's texts, each subparcel in its crop's colour. */
final class ParcelShape {
	private ParcelShape() {
	}

	/** POLYS: each {x0,y0,x1,y1,...}; they are scaled together, the aspect kept, into the box X,Y,W,H. */
	static void draw(Canvas c, Paint p, float x, float y, float w, float h, float[][] polys, int[] cols, float stroke, float alpha) {
		float x0 = 1e9f, y0 = 1e9f, x1 = -1e9f, y1 = -1e9f;
		for (float[] q : polys) for (int i = 0; i < q.length; i += 2) {
			x0 = Math.min(x0, q[i]);
			x1 = Math.max(x1, q[i]);
			y0 = Math.min(y0, q[i + 1]);
			y1 = Math.max(y1, q[i + 1]);
		}
		float pad = stroke;
		float s = Math.min((w - 2 * pad) / (x1 - x0), (h - 2 * pad) / (y1 - y0));
		float ox = x + (w - (x1 - x0) * s) / 2 - x0 * s, oy = y + (h - (y1 - y0) * s) / 2 - y0 * s;
		for (int k = 0; k < polys.length; k++) {
			float[] q = polys[k];
			Path path = new Path();
			for (int i = 0; i < q.length; i += 2) {
				if (i == 0) path.moveTo(ox + q[i] * s, oy + q[i + 1] * s);
				else path.lineTo(ox + q[i] * s, oy + q[i + 1] * s);
			}
			path.close();
			p.setStyle(Paint.Style.FILL);
			p.setColor(Glass.alpha(cols[k], alpha));
			c.drawPath(path, p);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(stroke);
			p.setStrokeJoin(Paint.Join.ROUND);
			p.setColor(Glass.alpha(UiKit.mix(cols[k], 0xFF000000, 0.45f), Math.min(1f, alpha * 1.1f)));
			c.drawPath(path, p);
		}
		p.setStyle(Paint.Style.FILL);
	}
}
