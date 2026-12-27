package ro.meteoalarm.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.Locale;

import ro.meteoalarm.android.core.Tr;

/**
 * v3.012 (Viorel 27.12, mockup "scale A"): the map's graphic scale, always 2 cm long on the screen
 * (only its values change with the zoom); a tap opens "1 cm on the screen = … on the ground".
 * v3.013: at the top right, under the map's buttons; the Terrain legend (TerrainLegend) under it.
 */
final class ScaleBar extends View {
	private final MapView map;
	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final float dp, sp, cm;
	private final boolean dark;
	private TextView bubble;
	private final Runnable hide = new Runnable() {
		public void run() {
			close();
		}
	};

	ScaleBar(Context ctx, MapView map, boolean dark) {
		super(ctx);
		this.map = map;
		this.dark = dark;
		DisplayMetrics m = ctx.getResources().getDisplayMetrics();
		dp = m.density;
		sp = Math.min(m.scaledDensity, m.density * 1.3f);
		// The screen's own dots per inch; some phones report nonsense, then the density's.
		float dpi = m.xdpi;
		if (dpi < m.densityDpi * 0.7f || dpi > m.densityDpi * 1.4f) dpi = m.densityDpi;
		cm = dpi / 2.54f;
		setClickable(true);
		setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				if (bubble != null) close();
				else open();
			}
		});
		map.setOnScale(new Runnable() {
			public void run() {
				describe();
				invalidate();
			}
		});
		describe();
	}

	/** Metres of ground in one centimetre of screen. */
	double metresPerCm() {
		return map.metresPerPixel() * cm;
	}

	static String distance(double m) {
		if (m >= 9950) return Math.round(m / 1000) + " km";
		if (m >= 995) return String.format(Locale.US, "%.1f", m / 1000).replace('.', ',') + " km";
		if (m >= 100) return Math.round(m / 10) * 10 + " m";
		return Math.round(m) + " m";
	}

	private String sentence() {
		return Tr.t("1 cm on the screen = %s on the ground", "1 cm pe ecran = %s pe teren").replace("%s", distance(metresPerCm()));
	}

	private String said = "";

	private void describe() {
		String s = sentence();
		if (s.equals(said)) return;
		said = s;
		setContentDescription(Tr.t("Map scale", "Scara hărții") + ": " + s);
		if (bubble != null) bubble.setText(s);
	}

	/** The same legend as words and small squares, for a panel. */
	static View legendRow(Context ctx, UiKit k) {
		UiKit.Wrap w = new UiKit.Wrap((android.app.Activity) ctx, k.px(12));
		String[] words = { Tr.t("lower ground", "loc jos"), Tr.t("higher", "mai sus"), Tr.t("water may gather here", "aici se poate aduna apa") };
		int[] colours = { 0xFF000000 | TerrainLayer.ramp(0), 0xFF000000 | TerrainLayer.ramp(1), 0xFF1E6EDC };
		for (int i = 0; i < words.length; i++) {
			android.text.SpannableString s = new android.text.SpannableString("■ " + words[i]);
			s.setSpan(new android.text.style.ForegroundColorSpan(colours[i]), 0, 1, 0);
			TextView t = k.text("", 13, k.ink, false);
			t.setText(s);
			w.addView(t);
		}
		return w;
	}

	int barHeight() {
		return Math.round(30 * dp + 14 * sp);
	}

	@Override
	protected void onMeasure(int ws, int hs) {
		paint.setTextSize(12.5f * sp);
		float w = 2 * cm + paint.measureText("00,0 km") + 16 * dp, h = barHeight();
		int max = MeasureSpec.getMode(ws) == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE : MeasureSpec.getSize(ws);
		setMeasuredDimension(Math.min(Math.round(w), max), Math.round(h));
	}

	@Override
	protected void onDraw(Canvas c) {
		paint.setStyle(Paint.Style.FILL);
		float h = getHeight(), top = h - barHeight();
		int back = dark ? 0xE6101C2C : 0xE6FFFFFF, ink = dark ? 0xFFFFFFFF : 0xFF09090B;
		paint.setTextSize(12.5f * sp);
		paint.setFakeBoldText(true);
		double per = metresPerCm();
		String one = distance(per), two = distance(2 * per);
		float full = 10 * dp + 2 * cm + paint.measureText(two) / 2 + 8 * dp;
		float wide = Math.min(getWidth(), full);
		// v3.013: the scale stands at the right, its box against the view's right edge.
		float x0 = getWidth() - wide + 10 * dp;
		paint.setColor(back);
		c.drawRoundRect(new RectF(getWidth() - wide, top, getWidth(), h), 10 * dp, 10 * dp, paint);
		float y = h - 13 * dp, bh = 6 * dp;
		for (int i = 0; i < 2; i++) {
			paint.setColor(i == 0 ? ink : (dark ? 0xFF64748B : 0xFFFFFFFF));
			c.drawRect(x0 + i * cm, y, x0 + (i + 1) * cm, y + bh, paint);
		}
		paint.setStyle(Paint.Style.STROKE);
		paint.setStrokeWidth(1.2f * dp);
		paint.setColor(ink);
		c.drawRect(x0, y, x0 + 2 * cm, y + bh, paint);
		c.drawLine(x0, y - 4 * dp, x0, y, paint);
		c.drawLine(x0 + cm, y - 4 * dp, x0 + cm, y, paint);
		c.drawLine(x0 + 2 * cm, y - 4 * dp, x0 + 2 * cm, y, paint);
		paint.setStyle(Paint.Style.FILL);
		float base = y - 7 * dp;
		c.drawText("0", x0 - paint.measureText("0") / 2, base, paint);
		// When the two values would touch (very large text), only the last one is written.
		if (paint.measureText(one) / 2 + paint.measureText(two) / 2 + 4 * dp < cm) c.drawText(one, x0 + cm - paint.measureText(one) / 2, base, paint);
		c.drawText(two, x0 + 2 * cm - paint.measureText(two) / 2, base, paint);
		paint.setFakeBoldText(false);
	}

	void open() {
		final ViewGroup parent = (ViewGroup) getParent();
		if (parent == null) return;
		close();
		TextView t = new TextView(getContext());
		t.setText(sentence());
		t.setTextSize(15 * TextSize.get(getContext()));
		t.setTypeface(Fonts.bold(getContext()));
		t.setTextColor(dark ? 0xFFFFFFFF : 0xFF09090B);
		t.setBackground(Glass.pill(dark ? 0xF5101C2C : 0xF7FFFFFF, Glass.edge(dark), 14 * dp, dp));
		t.setElevation(6 * dp);
		t.setPadding(Math.round(14 * dp), Math.round(10 * dp), Math.round(14 * dp), Math.round(10 * dp));
		t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
		int max = getRight() - Math.round(12 * dp);
		t.measure(MeasureSpec.makeMeasureSpec(Math.max(1, max), MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
		int left = Math.max(Math.round(8 * dp), getRight() - t.getMeasuredWidth()), y = getBottom() + Math.round(6 * dp);
		FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT);
		lp.leftMargin = left;
		lp.topMargin = y;
		parent.addView(t, lp);
		bubble = t;
		postDelayed(hide, 6000);
	}

	void close() {
		removeCallbacks(hide);
		if (bubble != null && bubble.getParent() != null) ((ViewGroup) bubble.getParent()).removeView(bubble);
		bubble = null;
	}

	@Override
	protected void onVisibilityChanged(View v, int visibility) {
		super.onVisibilityChanged(v, visibility);
		if (visibility != View.VISIBLE) close();
	}
}
