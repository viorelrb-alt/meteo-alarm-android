package ro.meteoalarm.android;

import android.content.Context;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.TypedValue;
import android.widget.TextView;

/**
 * v2.010 (Viorel 2026-11-17): a text that keeps to LINES rows (1 or 2) without breaking a word:
 * when it does not fit its room, its size goes down (to MIN of the size it was given at most).
 * Used on the Statistics and Edit parcel pages and for the grey texts of the ⚙︎ menu.
 */
class FitText extends TextView {
	private int lines;
	/** v3.023.01 (Viorel 28.12): the smallest size the text may shrink to, as a share of its size; below it the text ends with "…". */
	static final float FLOOR = 0.5f;
	private float min;
	private float base;
	/** A small note (TextSize.fixed): it never shrinks; it takes up to ROWS rows and then ends with "…". */
	private boolean kept;

	void keepSize(int rows) {
		kept = true;
		lines = rows;
		setSingleLine(false);
		setMaxLines(rows);
	}

	/** v2.047: at most this size in pixels (0: none), so titles of one page come out the same size. */
	float cap;

	FitText(Context c, int lines, float min) {
		super(c);
		this.lines = lines;
		this.min = min;
		if (lines == 1) setSingleLine(true);
		else if (lines < 100) setMaxLines(lines);
	}

	@Override
	public void setTextSize(int unit, float size) {
		base = TypedValue.applyDimension(unit, size, getResources().getDisplayMetrics());
		super.setTextSize(TypedValue.COMPLEX_UNIT_PX, base);
	}

	/** The size it was given (px), before any shrinking. */
	float base() {
		return base;
	}

	/** From now on one row (shrunk down to MIN). */
	FitText one(float min) {
		if (kept) return this;
		lines = 1;
		this.min = min;
		setSingleLine(true);
		setEllipsize(null);
		requestLayout();
		return this;
	}

	/** The title of a window (v3.032.04): one row while that keeps 80% of its size, else two rows, instead of tiny letters. */
	private float oneRow;

	FitText title() {
		if (kept) return this;
		lines = 2;
		oneRow = 0.8f;
		setSingleLine(false);
		setMaxLines(2);
		setEllipsize(null);
		requestLayout();
		return this;
	}

	/** At most N rows. */
	FitText rows(int n) {
		lines = n;
		setMaxLines(n);
		requestLayout();
		return this;
	}

	/** Did the size SZ leave the text whole in AVAIL pixels, on ROWS rows? */
	boolean fits(float sz, int avail, int rows) {
		String s = getText().toString();
		TextPaint p = new TextPaint(getPaint());
		p.setTextSize(sz);
		if (rows == 1) return p.measureText(s) <= avail;
		for (String w : s.split("\\s+"))
			if (p.measureText(w) > avail) return false;
		StaticLayout l = new StaticLayout(s, p, avail, Layout.Alignment.ALIGN_NORMAL, 1, 0, false);
		return l.getLineCount() <= rows;
	}

	boolean fits(float sz, int avail) {
		return fits(sz, avail, rows);
	}

	/** v3.023.01 (Viorel 28.12): the smallest letter size that is still read with the naked eye: 11 sp (the smallest size of Material's type scale). */
	static final float READABLE_SP = 11f;
	/** The rows the text uses now (a one-row text goes to two only when one row would be too small to read). */
	private int rows = 1;

	/** The size the text gets in AVAIL pixels; sets the rows it uses. */
	float sizeFor(int avail) {
		float sz = cap > 0 ? Math.min(base, cap) : base;
		float floor = Math.min(min, FLOOR);
		rows = lines;
		if (lines == 1) {
			float readable = Math.min(sz, TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, READABLE_SP, getResources().getDisplayMetrics()));
			float one = sz;
			while (one > readable && !fits(one, avail, 1)) one *= 0.95f;
			if (fits(Math.max(one, readable), avail, 1)) return Math.max(one, readable);
			// too small for one row: two rows, as large as the width allows (the words stay whole)
			float two = sz;
			while (two > readable && !fits(two, avail, 2)) two *= 0.95f;
			if (fits(Math.max(two, readable), avail, 2)) {
				rows = 2;
				return Math.max(two, readable);
			}
			// last resorts: smaller than readable on one row, down to the floor, then "..."
			float f = readable;
			while (f > base * floor && !fits(f, avail, 1)) f *= 0.95f;
			return Math.max(f, base * floor);
		}
		if (oneRow > 0) {
			float one = sz;
			while (one > sz * oneRow && !fits(one, avail, 1)) one *= 0.95f;
			if (one > sz * oneRow || fits(one, avail, 1)) return one;
		}
		while (sz > base * floor && !fits(sz, avail)) sz *= 0.95f;
		return Math.max(sz, base * floor);
	}

	@Override
	protected void onMeasure(int wSpec, int hSpec) {
		int avail = MeasureSpec.getSize(wSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight();
		if (!kept && base > 0 && avail > 0 && MeasureSpec.getMode(wSpec) != MeasureSpec.UNSPECIFIED) {
			float sz = sizeFor(avail);
			if (lines == 1) {
				if (rows == 2 && getMaxLines() != 2) {
					setSingleLine(false);
					setMaxLines(2);
				} else if (rows == 1 && getMaxLines() != 1) setSingleLine(true);
			}
			if (Math.abs(getTextSize() - sz) > 0.3f) super.setTextSize(TypedValue.COMPLEX_UNIT_PX, sz);
			// v3.021.01: when even the smallest size does not fit (large text, a long word), the end is cut with "…", not drawn over the edge.
			setEllipsize(fits(sz, avail, rows) ? null : android.text.TextUtils.TruncateAt.END);
		}
		super.onMeasure(wSpec, hSpec);
	}

	/** For a group of texts that should share one size: the factor that fits them all. */
	static float common(FitText[] ts) {
		float f = 1;
		for (FitText t : ts) {
			int avail = t.getWidth() - t.getCompoundPaddingLeft() - t.getCompoundPaddingRight();
			if (avail > 0 && t.base > 0) f = Math.min(f, t.sizeFor(avail) / t.base);
		}
		return f;
	}

}
