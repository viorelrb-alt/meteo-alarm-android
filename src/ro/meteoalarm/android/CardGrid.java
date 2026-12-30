package ro.meteoalarm.android;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/**
 * The cards of a list in COLS columns, every card as large as its cell (in the Parcels list since v2.290; on the Towns
 * page too since v3.026.01). The grid takes the room it is given, at most MAXW.
 */
final class CardGrid extends ViewGroup {
	final int cols, gap;
	private final int maxW;
	/** v3.026: the first LEAD children are not parcels (the map card). */
	int lead;
	/** v3.026.01 (Viorel 29.12, the towns): every row as high as the highest, so all the cards are the same size. */
	boolean even;
	private int[] lefts = new int[0], tops = new int[0], widths = new int[0], heights = new int[0];

	CardGrid(Context c, int cols, int gap, int maxW) {
		super(c);
		this.cols = cols;
		this.gap = gap;
		this.maxW = maxW;
	}

	/** V alone, as wide as the room it is given, at most MAXW. */
	static View capped(View v, int maxW) {
		CardGrid g = new CardGrid(v.getContext(), 1, 0, maxW);
		g.addView(v);
		return g;
	}

	@Override
	protected LayoutParams generateDefaultLayoutParams() {
		return new LayoutParams(-1, -2);
	}

	private static void size(View v, int w, int hSpec) {
		v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), hSpec);
	}

	/** Measures every card at the cell's size; fills the places. Returns the total height. */
	private int plan(int width) {
		int n = getChildCount();
		if (lefts.length != n) {
			lefts = new int[n];
			tops = new int[n];
			widths = new int[n];
			heights = new int[n];
		}
		int cw = (width - gap * (cols - 1)) / cols, y = 0, all = 0;
		int free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
		for (int i = 0; i < n; i++) {
			size(getChildAt(i), cw, free);
			all = Math.max(all, getChildAt(i).getMeasuredHeight());
		}
		for (int r = 0; r * cols < n; r++) {
			int h = even ? all : 0;
			for (int c = 0; c < cols && r * cols + c < n; c++) h = Math.max(h, getChildAt(r * cols + c).getMeasuredHeight());
			for (int c = 0; c < cols && r * cols + c < n; c++) {
				int i = r * cols + c;
				View v = getChildAt(i);
				// a lower card fills its cell: its drawing goes to the bottom edge, not only to its own height
				if (v.getMeasuredHeight() != h) size(v, cw, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
				lefts[i] = c * (cw + gap);
				tops[i] = y;
				widths[i] = cw;
				heights[i] = h;
			}
			y += h + gap;
		}
		return Math.max(0, y - gap);
	}

	@Override
	protected void onMeasure(int wm, int hm) {
		int w = Math.min(MeasureSpec.getSize(wm), maxW);
		setMeasuredDimension(w, plan(w));
	}

	@Override
	protected void onLayout(boolean ch, int l, int t, int r, int b) {
		put();
	}

	private void put() {
		for (int i = 0; i < getChildCount(); i++) getChildAt(i).layout(lefts[i], tops[i], lefts[i] + widths[i], tops[i] + heights[i]);
	}

	/** After a card moved: the places again at once, so the dragged card has its new place. */
	void settle() {
		if (getWidth() > 0) {
			plan(getWidth());
			put();
		}
		requestLayout();
	}

	/**
	 * v3.030.04 (Viorel 30.12): moves the child at FROM to TO without taking it out of the window: a card under the
	 * finger that is removed and added again gets ACTION_CANCEL and the drag stops after one place.
	 */
	void reorder(int from, int to) {
		if (from == to || from < 0 || to < 0 || from >= getChildCount() || to >= getChildCount()) return;
		View v = getChildAt(from);
		ViewGroup.LayoutParams lp = v.getLayoutParams();
		detachViewFromParent(from);
		attachViewToParent(v, to, lp);
		settle();
		invalidate();
	}

	/** The index of the cell under the point (grid coordinates), not counting the leading cards, or -1. */
	int cellAt(float x, float y) {
		for (int i = 0; i < getChildCount(); i++)
			if (x >= lefts[i] && x < lefts[i] + widths[i] && y >= tops[i] && y < tops[i] + heights[i] + gap) return i - lead;
		return -1;
	}
}
