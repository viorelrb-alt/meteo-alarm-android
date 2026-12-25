package ro.meteoalarm.android;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * v2.347 (Viorel 26.12): the date and the time side by side when both texts fit whole (also with large text), else one
 * under the other. The word "change" of the date box goes when only it is in the way.
 */
final class Pair extends LinearLayout {
	private final View date, time;
	private final int gap;

	Pair(Context c, View date, View time, int gap) {
		super(c);
		this.date = date;
		this.time = time;
		this.gap = gap;
		addView(date);
		addView(time);
	}

	private static float wide(View box, String tag) {
		View v = box.findViewWithTag(tag);
		if (!(v instanceof TextView)) return 0;
		TextView t = (TextView) v;
		float size = t instanceof FitText ? ((FitText) t).base() : t.getTextSize();
		android.text.TextPaint p = new android.text.TextPaint(t.getPaint());
		p.setTextSize(size);
		return p.measureText(t.getText().toString()) + t.getPaddingLeft() + t.getPaddingRight();
	}

	@Override
	protected void onMeasure(int wSpec, int hSpec) {
		int width = MeasureSpec.getSize(wSpec), pad = date.getPaddingLeft() + date.getPaddingRight() + 4;
		float label = wide(time, "label"), need = Math.max(wide(time, "value"), label) + pad;
		float value = Math.max(wide(date, "value"), wide(date, "label")), word = wide(date, "right");
		boolean beside = value + pad + need + gap <= width;
		View right = date.findViewWithTag("right");
		if (right != null) right.setVisibility(!beside || value + word + pad + need + gap <= width ? VISIBLE : GONE);
		setOrientation(beside ? HORIZONTAL : VERTICAL);
		LayoutParams a = (LayoutParams) date.getLayoutParams(), b = (LayoutParams) time.getLayoutParams();
		a.width = beside ? 0 : LayoutParams.MATCH_PARENT;
		a.weight = beside ? 1 : 0;
		b.width = beside ? (int) Math.ceil(need) : LayoutParams.MATCH_PARENT;
		b.leftMargin = beside ? gap : 0;
		b.topMargin = beside ? 0 : gap;
		a.height = b.height = LayoutParams.WRAP_CONTENT;
		setBaselineAligned(false);
		super.onMeasure(wSpec, hSpec);
	}
}
