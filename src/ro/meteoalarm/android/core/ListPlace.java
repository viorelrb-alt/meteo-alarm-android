package ro.meteoalarm.android.core;

/**
 * v2.301 (Viorel 24.12): where the list widget puts its temperature and weather icon. The left part
 * is in two columns: the temperature centred in the first one, the icon, as large as fits, centred
 * in the second. Plain numbers (layout dp), so it can be checked off the phone.
 */
public final class ListPlace {
	/** The icon's column is never narrower than this. */
	static final float ICON_MIN = 72f;

	/** The temperature's left edge, baseline, text size; the middle of its column. */
	public final float left, base, size, mid;
	/** The icon's square (x, y, side), as WxIcon draws it. */
	public final float iconX, iconY, iconSize;

	/**
	 * X, Y, W, H: the area; UNDER: the height kept free under the temperature (code lines);
	 * DIGITS: the digits' height wanted; TW1, DW1: the widths of the temperature and of "°" at size 1;
	 * BOX: where the icon's drawing is in its 200 x 200 square.
	 */
	public ListPlace(float x, float y, float w, float h, float under, float digits, float tw1, float dw1, float[] box) {
		float unit = tw1 + 0.55f * dw1, sz = digits / 0.72f, all = sz * unit + 1.5f, max = w - ICON_MIN - 8f;
		if (all > max) {
			sz *= max / all;
			all = max;
		}
		// The temperature's column: a bit over half, wider when the digits need it (-12°).
		float col = Math.min(w - ICON_MIN, Math.max(w * 0.55f, all + 8f));
		size = sz;
		mid = x + col / 2;
		left = mid - all / 2;
		base = y + (h - under) / 2 + sz * 0.36f;
		float iw = w - col - 4f, bw = box[2] - box[0], bh = box[3] - box[1];
		iconSize = Math.min(iw * 200 / bw, h * 200 / bh);
		iconX = x + col + (w - col) / 2 - iconSize * (box[0] + box[2]) / 400;
		iconY = y + h / 2 - iconSize * (box[1] + box[3]) / 400;
	}
}
