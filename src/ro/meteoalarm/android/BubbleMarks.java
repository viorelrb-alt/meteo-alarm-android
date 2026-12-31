package ro.meteoalarm.android;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import ro.meteoalarm.android.core.Screen;
import ro.meteoalarm.android.core.Theme;

/**
 * v3.032.03 (Viorel 31.12): the robot's bubble shows the small round buttons themselves in place of their names: the (?) button for "(?)", the
 * gear for the word before " ›" (the Settings, in every language). Only the drawing changes: the text stays whole for TalkBack.
 */
final class BubbleMarks extends ReplacementSpan {
	private final boolean gear, dark;
	private final float dp;
	private final int ink;
	private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
	/** The button and the room it takes in the line, in dp. */
	private static final float SIDE = 24, ROOM = 26;

	private BubbleMarks(boolean gear, boolean dark, float dp, int ink) {
		this.gear = gear;
		this.dark = dark;
		this.dp = dp;
		this.ink = ink;
	}

	/** TEXT with its buttons drawn. */
	static CharSequence of(String text, boolean dark, float dp, int ink) {
		SpannableString s = new SpannableString(text);
		for (int i = text.indexOf("(?)"); i >= 0; i = text.indexOf("(?)", i + 3)) s.setSpan(new BubbleMarks(false, dark, dp, ink), i, i + 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		int to = text.indexOf(" \u203a"), from = to;
		while (from > 0 && Character.isLetter(text.charAt(from - 1))) from--;
		if (to > from) s.setSpan(new BubbleMarks(true, dark, dp, ink), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		return s;
	}

	@Override
	public int getSize(Paint t, CharSequence s, int a, int b, Paint.FontMetricsInt fm) {
		if (fm != null) {
			Paint.FontMetricsInt f = t.getFontMetricsInt();
			int mid = (f.ascent + f.descent) / 2, half = Math.round(ROOM * dp / 2);
			fm.ascent = Math.min(f.ascent, mid - half);
			fm.descent = Math.max(f.descent, mid + half);
			fm.top = Math.min(f.top, fm.ascent);
			fm.bottom = Math.max(f.bottom, fm.descent);
		}
		return Math.round(ROOM * dp);
	}

	@Override
	public void draw(Canvas c, CharSequence s, int a, int b, float x, int top, int y, int bottom, Paint t) {
		Paint.FontMetricsInt f = t.getFontMetricsInt();
		float cx = x + ROOM * dp / 2, cy = y + (f.ascent + f.descent) / 2f, u = SIDE * dp / 52;
		if (!gear) {
			HelpButton.paint(c, p, cx, cy, u, dark);
			return;
		}
		float r = 26 * u;
		p.setStyle(Paint.Style.FILL);
		p.setColor(dark ? 0x73000000 : 0x29000000);
		c.drawCircle(cx, cy + 3 * u, r, p);
		p.setColor(Theme.elev(dark) & 0xFFFFFF | 0xF2000000);
		c.drawCircle(cx, cy, r, p);
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeWidth(1.5f * u);
		p.setColor(Theme.line(dark));
		c.drawCircle(cx, cy, r, p);
		float[] q = Screen.gearLine(cx, cy, 17 * u, 0);
		Path g = new Path();
		g.setFillType(Path.FillType.EVEN_ODD);
		g.moveTo(q[0], q[1]);
		for (int i = 2; i + 1 < q.length; i += 2) g.lineTo(q[i], q[i + 1]);
		g.close();
		g.addCircle(cx, cy, 17 * u * Screen.GEAR_HOLE, Path.Direction.CW);
		p.setStyle(Paint.Style.FILL);
		p.setColor(ink);
		c.drawPath(g, p);
	}
}
