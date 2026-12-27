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
 * With the Terrain layer on, its legend stands above the scale.
 */
final class ScaleBar extends View {
	private final MapView map;
	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final float dp, sp, cm;
	private final boolean dark;
	private TextView bubble;
	/** The bubble never goes above this line (the map's top buttons). */
	float topLimit;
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

	/** False where the legend stands elsewhere (in the plot page's panel). */
	boolean withLegend = true;

	private boolean legend() {
		return withLegend && map.terrainOn();
	}

	private static String[] legendWords() {
		return new String[] { Tr.t("lower ground", "loc jos"), Tr.t("↓ downhill", "↑ încotro coboară"), Tr.t("higher", "mai sus") };
	}

	/** The same legend as words and small squares, for a panel. */
	static View legendRow(Context ctx, UiKit k) {
		UiKit.Wrap w = new UiKit.Wrap((android.app.Activity) ctx, k.px(12));
		String[] words = legendWords();
		for (int i = 0; i < words.length; i++) {
			android.text.SpannableString s = new android.text.SpannableString(i == 1 ? words[i] : "■ " + words[i]);
			if (i != 1) s.setSpan(new android.text.style.ForegroundColorSpan(i == 0 ? 0xFF2B7FD9 : 0xFFD9822B), 0, 1, 0);
			TextView t = k.text("", 13, k.ink, false);
			t.setText(s);
			w.addView(t);
		}
		return w;
	}

	private float legendWidth() {
		paint.setTextSize(12.5f * sp);
		float w = 0;
		for (String s : legendWords()) w += paint.measureText(s);
		return w + 2 * 16 * dp + 2 * 12 * dp;
	}

	private float barHeight() {
		return 30 * dp + 14 * sp;
	}

	@Override
	protected void onMeasure(int ws, int hs) {
		paint.setTextSize(12.5f * sp);
		float w = 2 * cm + paint.measureText("00,0 km") + 16 * dp, h = barHeight();
		if (legend()) {
			w = Math.max(w, legendWidth() + 16 * dp);
			h += 14 * sp + 14 * dp;
		}
		int max = MeasureSpec.getMode(ws) == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE : MeasureSpec.getSize(ws);
		setMeasuredDimension(Math.min(Math.round(w), max), Math.round(h));
	}

	@Override
	protected void onDraw(Canvas c) {
		paint.setStyle(Paint.Style.FILL);
		float h = getHeight(), top = h - barHeight();
		int back = dark ? 0xE6101C2C : 0xE6FFFFFF, ink = dark ? 0xFFFFFFFF : 0xFF09090B;
		if (legend()) {
			RectF r = new RectF(0, 0, Math.min(getWidth(), legendWidth() + 16 * dp), 14 * sp + 10 * dp);
			paint.setColor(back);
			c.drawRoundRect(r, 8 * dp, 8 * dp, paint);
			paint.setTextSize(12.5f * sp);
			float x = 8 * dp, base = r.centerY() + 4.5f * sp;
			String[] w = legendWords();
			for (int i = 0; i < 3; i++) {
				if (i != 1) {
					paint.setColor(i == 0 ? 0xFF2B7FD9 : 0xFFD9822B);
					c.drawRoundRect(new RectF(x, r.centerY() - 6 * dp, x + 12 * dp, r.centerY() + 6 * dp), 3 * dp, 3 * dp, paint);
					x += 16 * dp;
				}
				paint.setColor(ink);
				c.drawText(w[i], x, base, paint);
				x += paint.measureText(w[i]) + 12 * dp;
			}
		}
		paint.setTextSize(12.5f * sp);
		paint.setFakeBoldText(true);
		double per = metresPerCm();
		String one = distance(per), two = distance(2 * per);
		float x0 = 10 * dp, full = x0 + 2 * cm + paint.measureText(two) / 2 + 8 * dp;
		paint.setColor(back);
		c.drawRoundRect(new RectF(0, top, Math.min(getWidth(), Math.max(full, x0 + 2 * cm + 10 * dp)), h), 10 * dp, 10 * dp, paint);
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
		int max = parent.getWidth() - getLeft() - Math.round(12 * dp);
		t.measure(MeasureSpec.makeMeasureSpec(Math.max(1, max), MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
		int left = getLeft(), y = getTop() - t.getMeasuredHeight() - Math.round(6 * dp);
		// No room above (small screen, large text): to the right of the scale.
		if (y < topLimit) {
			left = getRight() + Math.round(8 * dp);
			int room = parent.getWidth() - left - Math.round(8 * dp);
			if (room < 140 * dp) {
				left = getLeft();
				y = getBottom() + Math.round(4 * dp);
			} else {
				t.measure(MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
				y = getBottom() - t.getMeasuredHeight();
			}
		}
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
