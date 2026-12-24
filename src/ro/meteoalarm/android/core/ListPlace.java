package ro.meteoalarm.android.core;

/**
 * v2.303 (Viorel 24.12): the list widget's temperature and weather icon, on one middle line. The
 * icon ends at the right edge of the left part (as the texts under it); the temperature, as large
 * as fits, ends at the right edge of the room left of the icon. Plain numbers (layout dp), so it
 * can be checked off the phone.
 */
public final class ListPlace {
	/** The free room between the temperature and the icon, and the least one left of the temperature. */
	static final float GAP = 12f;
	/** The icon's part of the width: with one digit, and with two (23°, -12°), which need more room. */
	static final float ICON_ONE = 0.355f, ICON_TWO = 0.3f;

	/** The temperature's left edge, baseline, text size; its middle. */
	public final float left, base, size, mid;
	/** The icon's square (x, y, side), as WxIcon draws it. */
	public final float iconX, iconY, iconSize;

	/**
	 * W: the width from the widget's edge to the icon's right edge; Y, H: the rows' top and height;
	 * UNDER: the height kept free under the temperature (code lines); TW1, DW1: the widths of the
	 * temperature and of "°" for the text size 1, exact (measured at a large size: at size 1 the
	 * phone rounds them to whole pixels); BOX: where the icon's drawing is in its 200 x 200 square.
	 */
	public ListPlace(float w, float y, float h, float under, float tw1, float dw1, float[] box) {
		float unit = tw1 + 0.55f * dw1, bw = box[2] - box[0], bh = box[3] - box[1], cy = y + (h - under) / 2;
		float icon = Math.min(w * (unit > 1 ? ICON_TWO : ICON_ONE), (h - under) * 0.85f * bw / bh);
		iconSize = icon * 200 / bw;
		iconX = w - iconSize * box[2] / 200;
		iconY = cy - iconSize * (box[1] + box[3]) / 400;
		float right = w - icon - GAP;
		size = Math.min((h - under) * 0.88f / 0.72f, (right - GAP - 1.5f) / unit);
		float temp = size * unit + 1.5f; // 1.5: temp()'s space before the "°"
		left = right - temp;
		mid = left + temp / 2;
		base = cy + size * 0.36f;
	}
}
