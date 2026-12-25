package ro.meteoalarm.android;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/**
 * v2.347 (Viorel 26.12): a list of fields in as many columns as the width holds (one on a phone held upright, two
 * sideways, more on a tablet), in reading order, the columns as even as they can be. A view tagged {@link #KEEP} (a
 * heading) stays with the one after it.
 */
final class Columns extends ViewGroup {
	static final String KEEP = "keep";
	private final int min, gap;
	/** Each child's place (left, top), set while measuring. */
	private int[] at = new int[0];

	/** MIN = the narrowest column (px), GAP = the room between two columns. */
	Columns(Context c, int min, int gap) {
		super(c);
		this.min = min;
		this.gap = gap;
	}

	/** Moves the views of LIST into columns, which become its only child. */
	static void spread(ViewGroup list, int min, int gap) {
		Columns cols = new Columns(list.getContext(), min, gap);
		while (list.getChildCount() > 0) {
			View v = list.getChildAt(0);
			list.removeViewAt(0);
			cols.addView(v, v.getLayoutParams());
		}
		list.addView(cols, new android.widget.LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
	}

	@Override
	protected LayoutParams generateDefaultLayoutParams() {
		return new MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
	}

	@Override
	protected boolean checkLayoutParams(LayoutParams p) {
		return p instanceof MarginLayoutParams;
	}

	@Override
	protected void onMeasure(int wSpec, int hSpec) {
		int width = MeasureSpec.getSize(wSpec), count = getChildCount();
		int n = Math.max(1, Math.min(3, (width + gap) / (min + gap))), cw = (width - (n - 1) * gap) / n;
		int[] high = new int[count], top = new int[count];
		int sum = 0;
		for (int i = 0; i < count; i++) {
			View v = getChildAt(i);
			if (v.getVisibility() == GONE) continue;
			MarginLayoutParams l = (MarginLayoutParams) v.getLayoutParams();
			int w = l.width == LayoutParams.WRAP_CONTENT ? MeasureSpec.makeMeasureSpec(Math.max(0, cw - l.leftMargin - l.rightMargin), MeasureSpec.AT_MOST)
					: MeasureSpec.makeMeasureSpec(Math.max(0, cw - l.leftMargin - l.rightMargin), MeasureSpec.EXACTLY);
			v.measure(w, getChildMeasureSpec(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), 0, l.height));
			top[i] = l.topMargin;
			high[i] = v.getMeasuredHeight() + l.topMargin + l.bottomMargin;
			sum += high[i];
		}
		// the lowest height at which N columns, filled in order, take everything
		int lo = 0, hi = sum;
		while (lo < hi) {
			int mid = (lo + hi) / 2;
			if (place(high, top, n, cw, mid, false) <= n) hi = mid;
			else lo = mid + 1;
		}
		at = new int[2 * count];
		place(high, top, n, cw, lo, true);
		int tall = 0;
		for (int i = 0; i < count; i++) if (getChildAt(i).getVisibility() != GONE) tall = Math.max(tall, at[2 * i + 1] + getChildAt(i).getMeasuredHeight());
		setMeasuredDimension(width, tall);
	}

	/** Fills columns no higher than LIMIT; returns how many were needed. With SET the places are kept. */
	private int place(int[] high, int[] top, int n, int cw, int limit, boolean set) {
		int cols = 1, y = 0, i = 0, count = high.length;
		while (i < count) {
			int end = i, h = 0;
			do {
				h += high[end];
				end++;
			} while (end < count && KEEP.equals(getChildAt(end - 1).getTag()));
			if (y > 0 && y + h > limit && (!set || cols < n)) {
				cols++;
				y = 0;
			}
			for (; i < end; i++) {
				if (high[i] == 0) continue;
				// the first of a column starts at its top
				int t = y == 0 ? 0 : top[i];
				if (set) {
					at[2 * i] = (cols - 1) * (cw + gap) + ((MarginLayoutParams) getChildAt(i).getLayoutParams()).leftMargin;
					at[2 * i + 1] = y + t;
				}
				y += high[i] - (y == 0 ? top[i] : 0);
			}
		}
		return cols;
	}

	@Override
	protected void onLayout(boolean changed, int l, int t, int r, int b) {
		for (int i = 0; i < getChildCount(); i++) {
			View v = getChildAt(i);
			if (v.getVisibility() != GONE) v.layout(at[2 * i], at[2 * i + 1], at[2 * i] + v.getMeasuredWidth(), at[2 * i + 1] + v.getMeasuredHeight());
		}
	}
}
