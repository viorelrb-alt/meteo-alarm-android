package ro.meteoalarm.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

import ro.meteoalarm.android.core.Tr;

/** v3.013 (Viorel 27.12, mockup 4): what the colours and signs of the Terrain layer mean. */
final class TerrainLegend extends LinearLayout {
	private final float dp;
	private final boolean dark;
	private final TextView low, high, lineText, note, fold;

	TerrainLegend(Context ctx, boolean dark) {
		super(ctx);
		this.dark = dark;
		dp = ctx.getResources().getDisplayMetrics().density;
		setOrientation(VERTICAL);
		int pad = Math.round((low(ctx) ? 7 : 10) * dp);
		setPadding(pad, pad, pad, pad);
		setBackground(Glass.pill(dark ? 0xEB101C2C : 0xF0FFFFFF, Glass.edge(dark), 14 * dp, dp));
		View bar = new View(ctx);
		GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
				new int[] { 0xFF000000 | TerrainLayer.ramp(0), 0xFF000000 | TerrainLayer.ramp(0.5f), 0xFF000000 | TerrainLayer.ramp(1) });
		g.setCornerRadius(3 * dp);
		bar.setBackground(g);
		addView(bar, new LayoutParams(-1, Math.round(10 * dp)));
		LinearLayout ends = new LinearLayout(ctx);
		low = words(Tr.t("lower ground", "loc jos"));
		high = words("");
		high.setGravity(Gravity.RIGHT);
		ends.addView(low);
		ends.addView(high, new LayoutParams(0, -2, 1));
		addView(ends);
		row(0, Tr.t("water may gather here", "aici se poate aduna apa"));
		row(1, Tr.t("the way the ground falls", "încotro coboară terenul"));
		lineText = row(2, "");
		note = words("");
		note.setTextSize(11 * scale(ctx));
		addView(note);
		fold = words(Tr.t("Fold", "Restrânge"));
		fold.setText("\u25B4 " + fold.getText());
		fold.setPadding(Math.round(12 * dp), Math.round(7 * dp), Math.round(12 * dp), Math.round(7 * dp));
		fold.setBackground(Glass.pill(Glass.disc(dark), 0, 20 * dp, dp));
		LayoutParams fl = new LayoutParams(-2, -2);
		fl.gravity = Gravity.RIGHT;
		fl.topMargin = Math.round(4 * dp);
		addView(fold, fl);
		fold.setVisibility(GONE);
		values(Float.NaN, 0, 27);
	}

	/** v3.021: folded to the coloured line, or whole (with the "Fold" pill). */
	void setOpen(boolean open) {
		for (int k = 1; k < getChildCount(); k++) getChildAt(k).setVisibility(open ? VISIBLE : GONE);
		if (!open) setContentDescription(Tr.t("Terrain legend", "Legenda terenului"));
	}

	/** A low screen (small phone, landscape): the legend keeps small, so the parcel stays in sight. */
	private static boolean low(Context ctx) {
		return ctx.getResources().getConfiguration().screenHeightDp < 700;
	}

	private static float scale(Context ctx) {
		return low(ctx) ? Math.min(TextSize.get(ctx), 1f) * 0.92f : Math.min(TextSize.get(ctx), 1.3f);
	}

	private TextView words(String s) {
		TextView t = new TextView(getContext());
		t.setText(s);
		t.setTextSize(12 * scale(getContext()));
		t.setTypeface(Fonts.bold(getContext()));
		t.setTextColor(dark ? 0xFFFFFFFF : 0xFF09090B);
		return t;
	}

	private TextView row(final int kind, String s) {
		LinearLayout r = new LinearLayout(getContext());
		r.setGravity(Gravity.CENTER_VERTICAL);
		View sign = new View(getContext()) {
			private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float w = getWidth(), h = getHeight(), m = h / 2;
				int ink = dark ? 0xFFFFFFFF : 0xFF09090B;
				p.setStrokeWidth(2 * dp);
				p.setStrokeCap(Paint.Cap.ROUND);
				if (kind == 0) {
					p.setStyle(Paint.Style.FILL);
					p.setColor(0xFF1E6EDC);
					c.drawRect(0, 0, w, h, p);
					p.setColor(0xFFBFD6FA);
					c.save();
					c.clipRect(0, 0, w, h);
					for (float x = -h; x < w; x += 6 * dp) c.drawLine(x, h, x + h, 0, p);
					c.restore();
				} else if (kind == 1) {
					p.setStyle(Paint.Style.STROKE);
					p.setColor(ink);
					Path a = new Path();
					a.moveTo(dp, m);
					a.lineTo(w - 2 * dp, m);
					a.moveTo(w - 7 * dp, m - 4 * dp);
					a.lineTo(w - 2 * dp, m);
					a.lineTo(w - 7 * dp, m + 4 * dp);
					c.drawPath(a, p);
				} else {
					p.setStyle(Paint.Style.STROKE);
					p.setColor(dark ? 0xFFCBD5E1 : 0xFF334155);
					c.drawArc(new RectF(dp, m - 5 * dp, w - dp, m + 9 * dp), 205, 130, false, p);
					c.drawArc(new RectF(dp, m, w - dp, m + 14 * dp), 215, 110, false, p);
				}
			}
		};
		r.addView(sign, new LayoutParams(Math.round(20 * dp), Math.round(14 * dp)));
		TextView t = words(s);
		LayoutParams l = new LayoutParams(0, -2, 1);
		l.leftMargin = Math.round(8 * dp);
		r.addView(t, l);
		addView(r);
		return t;
	}

	static String metres(float m) {
		return m >= 3 ? "" + Math.round(m) : String.format(Locale.US, "%.1f", m).replace('.', ',').replace(",0", "");
	}

	/** RANGE: the metres between the lowest and highest ground (NaN: several parcels); STEP: between two lines. */
	void values(float range, float step, double cell) {
		high.setText(Tr.t("higher", "mai sus") + (Float.isNaN(range) ? "" : " · " + metres(range) + " m"));
		lineText.setText(step > 0 ? Tr.t("line: %s m of difference", "linie: %s m diferență").replace("%s", metres(step))
				: Tr.t("line: the same height", "linie: aceeași înălțime"));
		note.setText(Tr.t("A point about every %s m: small puddles do not show.", "Un punct la circa %s m: bălțile mici nu se văd.").replace("%s", "" + Math.round(cell)));
		StringBuilder all = new StringBuilder(Tr.t("Terrain legend", "Legenda terenului")).append(": ");
		all.append(low.getText()).append(", ").append(high.getText()).append(". ").append(lineText.getText()).append(". ").append(note.getText());
		setContentDescription(all);
	}

	void values(TerrainLayer.Item it) {
		if (it == null) values(Float.NaN, 0, 27);
		else values(it.range, it.step, it.t.cellM);
	}
}
