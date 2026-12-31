package ro.meteoalarm.android;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.353 (Viorel 26.12, mockup v4): the small (?) of the pages (of Farmer mode; since v2.354 of the others too), drawn as the main screen's "updated"
 * button (Screen.floatUpdated): the same rounded square, fill, thin edge and shadow; the sign thin, in the secondary
 * text's colour. The view is 48 dp (the touch area), the button itself 29 dp.
 */
final class HelpButton extends View {
	/** The view's size and the room (dp) the pages keep free at their bottom right for it. */
	static final int SIZE = 48, ROOM = 38;
	/** The button's middle (dp) from the view's right and bottom edges. */
	private static final float CX = 24, CY = 20;
	/** One unit of the main screen's canvas (52 = the button), in dp. */
	private static final float UNIT = 29f / 52;

	private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
	final boolean dark;
	private final float u, dp;

	HelpButton(Activity a, boolean dark) {
		super(a);
		this.dark = dark;
		dp = a.getResources().getDisplayMetrics().density;
		u = UNIT * dp;
		setContentDescription(Tr.t("Help for this screen", "Ajutor pentru acest ecran"));
	}

	/** v3.032: the robot's phone stands over the corner of this activity's page: the (?) and the robot's button floating there are away meanwhile. */
	private static java.lang.ref.WeakReference<android.content.Context> under;

	static void covered(android.content.Context c, boolean on) {
		if (on) under = new java.lang.ref.WeakReference<android.content.Context>(c);
		else if (under != null && under.get() == c) under = null;
	}

	/** Away or back, before each drawing. */
	void showCovered() {
		boolean off = under != null && under.get() == getContext() && getParent() instanceof android.widget.FrameLayout;
		if (off != away) {
			away = off;
			setAlpha(off ? 0f : 1f);
			setClickable(!off);
			setImportantForAccessibility(off ? IMPORTANT_FOR_ACCESSIBILITY_NO : IMPORTANT_FOR_ACCESSIBILITY_AUTO);
		}
	}

	private boolean away;

	/** v2.354 (Viorel 26.12): the button at the bottom right of ROOT; CLICK shows what the screen can do. */
	static HelpButton add(Activity a, android.widget.FrameLayout root, boolean dark, OnClickListener click) {
		HelpButton b = new HelpButton(a, dark);
		b.setOnClickListener(click);
		int side = Math.round(SIZE * b.dp);
		android.widget.FrameLayout.LayoutParams l = new android.widget.FrameLayout.LayoutParams(side, side, android.view.Gravity.BOTTOM | android.view.Gravity.RIGHT);
		l.rightMargin = Math.round(4 * b.dp);
		root.addView(b, l);
		return b;
	}

	/** v3.031: the button with the robot's face beside this one (RobotButton), and the listener that keeps it at its side. */
	RobotButton robot;
	android.view.ViewTreeObserver.OnPreDrawListener followRobot;

	@Override
	protected void onAttachedToWindow() {
		super.onAttachedToWindow();
		RobotButton.attach(this);
	}

	@Override
	protected void onDetachedFromWindow() {
		RobotButton.detach(this);
		super.onDetachedFromWindow();
	}

	/** The rounded square of Screen.roundRectPoly: each corner a quadratic curve as long as half the side. */
	private static Path shape(float cx, float cy, float s) {
		float h = s / 2;
		Path q = new Path();
		q.moveTo(cx, cy - h);
		q.quadTo(cx + h, cy - h, cx + h, cy);
		q.quadTo(cx + h, cy + h, cx, cy + h);
		q.quadTo(cx - h, cy + h, cx - h, cy);
		q.quadTo(cx - h, cy - h, cx, cy - h);
		q.close();
		return q;
	}

	@Override
	protected void onDraw(Canvas c) {
		paint(c, p, getWidth() - CX * dp, getHeight() - CY * dp, u, dark);
	}

	/** The button's drawing round X, Y, with U = one unit of 52: on the screen, and in the robot's bubble (BubbleMarks). */
	static void paint(Canvas c, Paint p, float x, float y, float u, boolean dark) {
		float r = 26 * u;
		p.setStyle(Paint.Style.FILL);
		p.setColor(dark ? 0x73000000 : 0x29000000);
		c.drawCircle(x, y + 3 * u, r, p);
		Path s = shape(x, y, 52 * u);
		p.setColor(Theme.elev(dark) & 0xFFFFFF | 0xF2000000);
		c.drawPath(s, p);
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeWidth(1.5f * u);
		p.setColor(Theme.line(dark));
		c.drawPath(s, p);
		// the sign: ro.meteoalarm.android.core.Screen.HELP_SIGN, a thin round line and its dot
		float[] q = ro.meteoalarm.android.core.Screen.HELP_SIGN;
		p.setStrokeWidth(2.2f * u);
		p.setStrokeCap(Paint.Cap.ROUND);
		p.setStrokeJoin(Paint.Join.ROUND);
		p.setColor(Theme.dim(dark));
		Path sign = new Path();
		sign.moveTo(x + q[0] * u, y + q[1] * u);
		for (int i = 2; i + 1 < q.length; i += 2) sign.lineTo(x + q[i] * u, y + q[i + 1] * u);
		c.drawPath(sign, p);
		p.setStyle(Paint.Style.FILL);
		c.drawCircle(x, y + 10.2f * u, 1.55f * u, p);
	}
}
