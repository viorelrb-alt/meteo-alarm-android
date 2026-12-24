package ro.meteoalarm.android;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.List;

import ro.meteoalarm.android.core.OffMap;

/** v2.310: draws the maps kept on the phone (OffMap) under MapView, as the approved mockups: calm greys and blue, light and dark. */
final class OffDraw {
	private static final int[] LIGHT = { 0xFFBFD6EA, 0xFFE9EBE4, 0xFFF8F8F3, 0xFF253960, 0xFF6E7F9C, 0xFFA9B3C4, 0xFFFFFFFF, 0xFF05090F };
	private static final int[] DARK = { 0xFF0A1E38, 0xFF161B24, 0xFF222A36, 0xFFA9B4C8, 0xFF8996AD, 0xFF4D5A70, 0xFF0A0E16, 0xFFFFFFFF };
	static final int SEA = 0, GROUND = 1, REGION = 2, EDGE = 3, BIG = 4, ROAD = 5, HALO = 6, LABEL = 7;

	private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Path path = new Path();
	private float[] seg = new float[4096];
	private int n;

	static int color(int what, boolean dark) {
		return (dark ? DARK : LIGHT)[what];
	}

	/** The world's land LAND and the kept MAPS; WORLD = the world's width in pixels, LEFT, TOP = the view's corner in it. */
	void draw(Canvas c, int w, int h, double world, double left, double top, double zoom, float dp, boolean dark, OffMap land, List<OffMap> maps) {
		double k = world / OffMap.ONE;
		c.drawColor(color(land == null ? GROUND : SEA, dark));
		if (land != null) {
			surfaces(c, land, OffMap.LAND, color(GROUND, dark), w, h, k, left, top);
			surfaces(c, land, OffMap.WATER, color(SEA, dark), w, h, k, left, top);
		}
		for (OffMap m : maps) if (m.type == OffMap.REGION) {
			surfaces(c, m, OffMap.LAND, color(REGION, dark), w, h, k, left, top);
			surfaces(c, m, OffMap.WATER, color(SEA, dark), w, h, k, left, top);
			lines(c, m, OffMap.RIVER, color(SEA, dark), 2 * dp, w, h, k, left, top, false);
		}
		for (OffMap m : maps) if (m.type == OffMap.TOWN) {
			if (zoom < 10.5) continue;
			// Inside the kept streets the ground is the region's.
			p.setStyle(Paint.Style.FILL);
			p.setColor(color(REGION, dark));
			boolean coast = false;
			for (OffMap.Shape q : m.shapes) coast |= q.kind == OffMap.COAST;
			if (!coast) c.drawRect((float) (OffMap.ux(m.w) * k - left), (float) (OffMap.uy(m.n) * k - top), (float) (OffMap.ux(m.e) * k - left), (float) (OffMap.uy(m.s) * k - top), p);
			surfaces(c, m, OffMap.WATER, color(SEA, dark), w, h, k, left, top);
			lines(c, m, OffMap.RIVER, color(SEA, dark), 2.5f * dp, w, h, k, left, top, false);
			lines(c, m, OffMap.COAST, color(EDGE, dark), 1.2f * dp, w, h, k, left, top, false);
		}
		// The roads grow with the zoom.
		float g = (float) Math.max(0.5, Math.min(2.4, Math.pow(1.35, zoom - 13)));
		for (OffMap m : maps) {
			boolean t = m.type == OffMap.TOWN;
			if (t && zoom < 10.5) continue;
			if (t && zoom >= 12.5) lines(c, m, OffMap.SMALL, color(ROAD, dark), 1.6f * g * dp, w, h, k, left, top, false);
			if (t || zoom >= 9) lines(c, m, OffMap.MIDDLE, color(ROAD, dark), 2.4f * g * dp, w, h, k, left, top, false);
			lines(c, m, OffMap.MAIN, color(t || zoom >= 9 ? BIG : ROAD, dark), 2.6f * g * dp, w, h, k, left, top, false);
			lines(c, m, OffMap.BIG, color(BIG, dark), 3.6f * g * dp, w, h, k, left, top, false);
			if (t && zoom >= 12) lines(c, m, OffMap.RAIL, color(EDGE, dark), 1.2f * dp, w, h, k, left, top, true);
			if (!t) lines(c, m, OffMap.LAND, color(EDGE, dark), 1.6f * dp, w, h, k, left, top, false);
		}
	}

	private static boolean out(OffMap.Shape q, int w, int h, double k, double left, double top) {
		return q.x1 * k < left || q.x0 * k > left + w || q.y1 * k < top || q.y0 * k > top + h;
	}

	private void surfaces(Canvas c, OffMap m, byte kind, int color, int w, int h, double k, double left, double top) {
		path.rewind();
		path.setFillType(kind == OffMap.LAND ? Path.FillType.EVEN_ODD : Path.FillType.WINDING);
		boolean one = m.type == OffMap.REGION && m.name.length() == 0; // the coarse land: each cell by itself
		p.setStyle(Paint.Style.FILL);
		p.setColor(color);
		for (OffMap.Shape q : m.shapes) {
			if (q.kind != kind || out(q, w, h, k, left, top)) continue;
			float lx = 0, ly = 0;
			for (int i = 0; i < q.x.length; i++) {
				float x = (float) (q.x[i] * k - left), y = (float) (q.y[i] * k - top);
				if (i == 0) path.moveTo(x, y);
				else if (Math.abs(x - lx) + Math.abs(y - ly) < 1.5f && i < q.x.length - 1) continue;
				else path.lineTo(x, y);
				lx = x;
				ly = y;
			}
			path.close();
			if (one || kind == OffMap.WATER) {
				c.drawPath(path, p);
				path.rewind();
			}
		}
		if (!path.isEmpty()) c.drawPath(path, p);
	}

	private void lines(Canvas c, OffMap m, byte kind, int color, float width, int w, int h, double k, double left, double top, boolean dash) {
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeCap(dash ? Paint.Cap.BUTT : Paint.Cap.ROUND);
		p.setStrokeWidth(width);
		p.setColor(color);
		n = 0;
		path.rewind();
		for (OffMap.Shape q : m.shapes) {
			if (q.kind != kind || out(q, w, h, k, left, top)) continue;
			float lx = 0, ly = 0;
			for (int i = 0; i < q.x.length; i++) {
				float x = (float) (q.x[i] * k - left), y = (float) (q.y[i] * k - top);
				if (i > 0) {
					if (Math.abs(x - lx) + Math.abs(y - ly) < 1.5f && i < q.x.length - 1) continue;
					// A piece wholly on one side of the screen is not drawn.
					boolean off = x < -width && lx < -width || y < -width && ly < -width || x > w + width && lx > w + width || y > h + width && ly > h + width;
					if (!off) {
						if (dash) {
							path.moveTo(lx, ly);
							path.lineTo(x, y);
						} else {
							if (n + 4 > seg.length) seg = java.util.Arrays.copyOf(seg, seg.length * 2);
							seg[n++] = lx;
							seg[n++] = ly;
							seg[n++] = x;
							seg[n++] = y;
						}
					}
				}
				lx = x;
				ly = y;
			}
		}
		if (dash) {
			p.setPathEffect(new DashPathEffect(new float[] { width * 5, width * 3 }, 0));
			c.drawPath(path, p);
			p.setPathEffect(null);
		} else if (n > 0) c.drawLines(seg, 0, n, p);
	}

	/** The streets' names along them (from zoom 14); USED: the places taken already. */
	void streets(Canvas c, int w, int h, double world, double left, double top, double zoom, float sp, boolean dark, List<OffMap> maps, List<RectF> used) {
		if (zoom < 14) return;
		double k = world / OffMap.ONE;
		java.util.Set<String> done = new java.util.HashSet<String>();
		p.setTextSize(13 * sp);
		p.setStrokeJoin(Paint.Join.ROUND);
		int drawn = 0;
		for (byte kind : new byte[] { OffMap.BIG, OffMap.MAIN, OffMap.MIDDLE, OffMap.SMALL }) {
			if (kind == OffMap.SMALL && zoom < 15.5) break;
			for (OffMap m : maps) for (OffMap.Shape q : m.shapes) {
				if (m.type != OffMap.TOWN || drawn >= 30) break;
				if (q.kind != kind || q.name.length() == 0 || done.contains(q.name) || out(q, w, h, k, left, top)) continue;
				float tw = p.measureText(q.name);
				// Its longest straight piece on the screen, if the name fits along it.
				float best = 0, bx = 0, by = 0, ang = 0;
				for (int i = 0; i < q.x.length - 1; i++) {
					float x0 = (float) (q.x[i] * k - left), y0 = (float) (q.y[i] * k - top);
					for (int j = i + 1; j < q.x.length && j < i + 5; j++) {
						float x1 = (float) (q.x[j] * k - left), y1 = (float) (q.y[j] * k - top);
						float mx = (x0 + x1) / 2, my = (y0 + y1) / 2, l = (float) Math.hypot(x1 - x0, y1 - y0);
						if (l <= best || mx < 0 || mx > w || my < 0 || my > h) continue;
						if (j > i + 1 && bend(q, i, j, k) > 6 * sp) break;
						best = l;
						bx = mx;
						by = my;
						ang = (float) Math.toDegrees(Math.atan2(y1 - y0, x1 - x0));
					}
				}
				if (best < tw * 0.9f) continue;
				if (ang > 90) ang -= 180;
				if (ang < -90) ang += 180;
				double a = Math.toRadians(ang);
				float hw = (float) (Math.abs(Math.cos(a)) * tw / 2 + 8 * sp), hh = (float) (Math.abs(Math.sin(a)) * tw / 2 + 8 * sp);
				RectF r = new RectF(bx - hw, by - hh, bx + hw, by + hh);
				boolean free = true;
				for (RectF u : used) free &= !RectF.intersects(u, r);
				if (!free) continue;
				used.add(r);
				done.add(q.name);
				drawn++;
				c.save();
				c.rotate(ang, bx, by);
				p.setStyle(Paint.Style.STROKE);
				p.setStrokeWidth(3 * sp);
				p.setColor(color(HALO, dark));
				c.drawText(q.name, bx - tw / 2, by + 4.5f * sp, p);
				p.setStyle(Paint.Style.FILL);
				p.setColor(color(LABEL, dark));
				c.drawText(q.name, bx - tw / 2, by + 4.5f * sp, p);
				c.restore();
			}
		}
	}

	/** How far (pixels) the street leaves the straight line between its points I and J. */
	private static double bend(OffMap.Shape q, int i, int j, double k) {
		double dx = q.x[j] - q.x[i], dy = q.y[j] - q.y[i], l = Math.max(1, Math.hypot(dx, dy)), d = 0;
		for (int m = i + 1; m < j; m++) d = Math.max(d, Math.abs((q.x[m] - q.x[i]) * dy - (q.y[m] - q.y[i]) * dx) / l);
		return d * k;
	}
}
