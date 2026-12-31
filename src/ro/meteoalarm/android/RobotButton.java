package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.031 (Viorel 30.12): the button with the robot's face beside every (?). Touched, it calls the robot: it comes to the front, waves and says
 * a short tip. The same rounded square as the (?) (the same size, fill, edge and shadow), 8 dp to its left. It is not there when the guide is
 * off (Settings > Guide for the farmer) nor while a tutorial runs, and only where the screen has a robot (the Farmer pages and the weather screens).
 */
final class RobotButton extends View {
	/** The visible button (dp) and the gap to the (?) (dp). */
	static final float SIDE = 29, GAP = 8;

	private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
	final boolean dark;
	private final float dp;
	/** The visible square, in pixels (0: SIDE dp). */
	float side;
	/** The HelpButton this one stands beside (null: the weather screen's own (?)). */
	HelpButton help;
	private static final java.util.Set<RobotButton> ALL = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<RobotButton, Boolean>());

	/** The guide was turned on or off: every button follows at once, without waiting for a drawing. */
	static void refreshAll() {
		for (RobotButton r : new java.util.ArrayList<RobotButton>(ALL)) {
			if (r.help != null) r.follow(r.help);
			else if (!wanted(r.getContext())) r.setVisibility(View.GONE);
		}
	}

	/** The button is drawn in the middle of the view (the weather screen's own (?)); else at the corner of a HelpButton's 48 dp view. */
	boolean centered;
	/** In a window's title row (a LinearLayout): it has its own place there, no translation. */
	boolean inRow;

	RobotButton(Context c, boolean dark) {
		super(c);
		this.dark = dark;
		ALL.add(this);
		dp = c.getResources().getDisplayMetrics().density;
		setContentDescription(Tr.t("Call the guide", "Cheamă ghidul"));
		setOnClickListener(new OnClickListener() {
			public void onClick(View v) {
				Companion k = Companion.of(getContext());
				if (k != null) k.summon();
			}
		});
	}

	/** Beside a HelpButton: the same place and room, SIDE + GAP dp to its left, following its visibility and its moves (the weather screen moves it). */
	static void attach(final HelpButton h) {
		h.post(new Runnable() {
			public void run() {
				if (h.robot != null || !h.isAttachedToWindow()) return;
				final RobotButton r = new RobotButton(h.getContext(), h.dark);
				ViewGroup.LayoutParams lp = h.getLayoutParams();
				if (h.getParent() instanceof FrameLayout) {
					FrameLayout fp = (FrameLayout) h.getParent();
					fp.addView(r, fp.indexOfChild(h) + 1, new FrameLayout.LayoutParams((FrameLayout.LayoutParams) lp));
				} else if (h.getParent() instanceof android.widget.LinearLayout && lp instanceof android.widget.LinearLayout.LayoutParams) {
					// the (?) in a window's title row: the robot's button stands in the row, left of it
					android.widget.LinearLayout lr = (android.widget.LinearLayout) h.getParent();
					r.inRow = true;
					lr.addView(r, lr.indexOfChild(h), new android.widget.LinearLayout.LayoutParams((android.widget.LinearLayout.LayoutParams) lp));
				} else return;
				h.robot = r;
				r.help = h;
				h.followRobot = new android.view.ViewTreeObserver.OnPreDrawListener() {
					public boolean onPreDraw() {
						h.showCovered();
						r.follow(h);
						return true;
					}
				};
				h.getViewTreeObserver().addOnPreDrawListener(h.followRobot);
				r.follow(h);
			}
		});
	}

	static void detach(HelpButton h) {
		if (h.followRobot != null && h.getViewTreeObserver().isAlive()) h.getViewTreeObserver().removeOnPreDrawListener(h.followRobot);
		h.followRobot = null;
		// not at once: the parent may be detaching all its children just now
		final RobotButton r = h.robot;
		h.robot = null;
		if (r != null) new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
			public void run() {
				if (r.getParent() instanceof ViewGroup) ((ViewGroup) r.getParent()).removeView(r);
			}
		});
	}

	/** Shown while the (?) is shown, the guide is on and no tutorial runs. */
	static boolean wanted(Context c) {
		Companion k = Companion.of(c);
		return k != null && Companion.on(c) && !k.touring();
	}

	void follow(View help) {
		boolean show = help.getVisibility() == View.VISIBLE && help.getAlpha() > 0 && wanted(getContext());
		if (show != (getVisibility() == View.VISIBLE)) setVisibility(show ? View.VISIBLE : View.GONE);
		if (!inRow) {
			setTranslationX(help.getTranslationX() - (SIDE + GAP) * dp);
			setTranslationY(help.getTranslationY());
			// the window has moved the (?) (Cancel and Save went down or up): this one goes with it
			if (getLayoutParams() instanceof FrameLayout.LayoutParams && help.getLayoutParams() instanceof FrameLayout.LayoutParams) {
				FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) getLayoutParams(), q = (FrameLayout.LayoutParams) help.getLayoutParams();
				if (l.bottomMargin != q.bottomMargin || l.rightMargin != q.rightMargin || l.topMargin != q.topMargin || l.gravity != q.gravity) setLayoutParams(new FrameLayout.LayoutParams(q));
			}
		}
		setAlpha(help.getAlpha());
	}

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
		float s = side > 0 ? side : SIDE * dp, u = s / 52;
		float x = centered ? getWidth() / 2f : getWidth() - 24 * dp, y = centered ? getHeight() / 2f : getHeight() - 20 * dp;
		p.setStyle(Paint.Style.FILL);
		p.setColor(dark ? 0x73000000 : 0x29000000);
		c.drawCircle(x, y + 3 * u, 26 * u, p);
		Path path = shape(x, y, 52 * u);
		p.setColor(Theme.elev(dark) & 0xFFFFFF | 0xF2000000);
		c.drawPath(path, p);
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeWidth(1.5f * u);
		p.setColor(Theme.line(dark));
		c.drawPath(path, p);
		Bitmap f = Companion.face(getContext());
		if (f != null) {
			float w = 52 * u * 0.84f, h = w * f.getHeight() / f.getWidth();
			p.setStyle(Paint.Style.FILL);
			p.setFilterBitmap(true);
			c.drawBitmap(f, null, new RectF(x - w / 2, y - h / 2 + 52 * u * 0.02f, x + w / 2, y + h / 2 + 52 * u * 0.02f), p);
		}
	}
}
