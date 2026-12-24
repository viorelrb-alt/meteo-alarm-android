package ro.meteoalarm.android.core;

/**
 * v2.302 (Viorel 24.12): the list widget's temperature and weather icon, as on the "4x2 days"
 * widget: both large, on the same middle line, with the same free room left of the temperature,
 * between the two and right of the icon (from the widget's edge to the list). The two share the
 * width equally; two digits take a bit more. Plain numbers (layout dp), so it can be checked off
 * the phone.
 */
public final class ListPlace {
	/** The least free room left, between and right. */
	static final float AIR = 16f;
	/** The most of the two drawings' width the temperature takes. */
	static final float TEMP_MOST = 0.6f;

	/** The temperature's left edge, baseline, text size; the middle of its column. */
	public final float left, base, size, mid;
	/** The icon's square (x, y, side), as WxIcon draws it. */
	public final float iconX, iconY, iconSize;

	/**
	 * X, Y, W, H: the area; UNDER: the height kept free under the temperature (code lines);
	 * TW1, DW1: the widths of the temperature and of "°" at size 1; BOX: where the icon's drawing is
	 * in its 200 x 200 square.
	 */
	public ListPlace(float x, float y, float w, float h, float under, float tw1, float dw1, float[] box) {
		float unit = tw1 + 0.55f * dw1, tall = (h - under) * 0.88f / 0.72f, both = w - 3 * AIR;
		// "9°" is at most half; "23°", "-12°" may take up to TEMP_MOST.
		size = Math.min(tall, both * (unit > 1 ? TEMP_MOST : 0.5f) / unit);
		float temp = size * unit, bw = box[2] - box[0], bh = box[3] - box[1];
		float icon = Math.min(both - temp, (h - under) * bw / bh), gap = (w - temp - icon) / 3;
		left = x + gap;
		mid = left + temp / 2;
		float cy = y + (h - under) / 2;
		base = cy + size * 0.36f;
		iconSize = icon * 200 / bw;
		iconX = x + 2 * gap + temp - iconSize * box[0] / 200;
		iconY = cy - iconSize * (box[1] + box[3]) / 400;
	}
}
