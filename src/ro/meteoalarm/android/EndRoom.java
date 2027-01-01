package ro.meteoalarm.android;

import android.graphics.Rect;
import android.graphics.RectF;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * v3.040.03 (Viorel 01.01: "the screens scroll up too much"): the room at the end of a page that scrolls. The page stops with its last row at
 * the bottom of the screen; there is more room only where the floating (?) and the robot's button would otherwise stand on a text or on a
 * button, and then only as much as it takes. Measured again whenever the page, its texts, the screen or the two buttons change.
 */
final class EndRoom implements ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
	/** The room (dp) under the last row when nothing floats over it. */
	static final int LEAST = 8;
	/** A page whose (?) is not a HelpButton (the weather screen draws its own) says where the two buttons are, in the window. */
	interface Marks {
		List<RectF> marks();
	}

	private final ScrollView sv;
	private final View page, over;
	private final Marks marks;
	/** Something on the page was laid out again since the last measuring; and where the (?) and the buttons stood then. */
	private boolean fresh = true;
	private int seen;

	private EndRoom(ScrollView sv, View page, View over, Marks marks) {
		this.sv = sv;
		this.page = page;
		this.over = over;
		this.marks = marks;
	}

	/** PAGE, inside SV, keeps at its bottom just the room it needs. OVER: buttons floating over the end of SV, which the last row stays above (or null). */
	static void keep(ScrollView sv, View page, View over, Marks marks) {
		final EndRoom e = new EndRoom(sv, page, over, marks);
		sv.addOnAttachStateChangeListener(e);
		View.OnLayoutChangeListener again = new View.OnLayoutChangeListener() {
			public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
				e.fresh = true;
			}
		};
		page.addOnLayoutChangeListener(again);
		sv.addOnLayoutChangeListener(again);
		if (sv.isAttachedToWindow()) e.onViewAttachedToWindow(sv);
	}

	static void keep(ScrollView sv, View page) {
		keep(sv, page, null, null);
	}

	@Override
	public void onViewAttachedToWindow(View v) {
		fresh = true;
		sv.getViewTreeObserver().addOnPreDrawListener(this);
	}

	@Override
	public void onViewDetachedFromWindow(View v) {
		sv.getViewTreeObserver().removeOnPreDrawListener(this);
	}

	@Override
	public boolean onPreDraw() {
		if (sv.getHeight() == 0 || sv.isLayoutRequested() || Tour.holds(sv.getChildAt(0)) || Tour.holds(page)) return true;
		int now = places();
		if (!fresh && now == seen) return true;
		fresh = false;
		seen = now;
		int least = px(LEAST);
		if (over != null && over.getVisibility() == View.VISIBLE && over.getHeight() > over.getPaddingTop() + over.getPaddingBottom()) {
			int[] a = new int[2], b = new int[2];
			sv.getLocationInWindow(a);
			over.getLocationInWindow(b);
			least = Math.max(least, a[1] + sv.getHeight() - b[1] + Math.max(0, px(LEAST) - over.getPaddingTop()));
		}
		int want = need(sv, page, least, marks == null ? null : marks.marks());
		if (want < 0 || want == page.getPaddingBottom()) return true;
		page.setPadding(page.getPaddingLeft(), page.getPaddingTop(), page.getPaddingRight(), want);
		return true;
	}

	/** Where the floating things stand now: a change is measured again, a page that only scrolls is not. */
	private int places() {
		int n = 7;
		HelpButton h = marks == null ? helpOver(sv) : null;
		int[] at = new int[2];
		for (View v : new View[] { h, over, sv }) if (v != null) {
			v.getLocationInWindow(at);
			n = ((n * 31 + at[0]) * 31 + at[1]) * 31 + v.getVisibility() * 7 + v.getHeight();
		}
		if (h != null) n = n * 31 + (Companion.on(sv.getContext()) ? 1 : 0);
		if (marks != null) for (RectF r : marks.marks()) n = n * 31 + r.hashCode();
		return n;
	}

	private int px(float d) {
		return Math.round(d * sv.getResources().getDisplayMetrics().density);
	}

	/**
	 * The room (px) PAGE needs at its bottom, at least LEAST, so that with SV scrolled to its end no text and no button is under the
	 * (?) or the robot's button; -1 when it cannot be told now (the (?) is away: a tutorial runs, or the keyboard is open).
	 */
	static int need(ScrollView sv, View page, int least, List<RectF> marks) {
		float dp = sv.getResources().getDisplayMetrics().density;
		if (marks == null) {
			HelpButton h = helpOver(sv);
			if (h == null) return least;
			if (h.getVisibility() != View.VISIBLE || h.getWidth() == 0) return -1;
			marks = new ArrayList<RectF>();
			marks.add(square(h, 0, dp));
			if (Companion.on(h.getContext()) && Companion.of(h.getContext()) != null) marks.add(square(h, (RobotButton.SIDE + RobotButton.GAP) * dp, dp));
		}
		int[] at = new int[2];
		sv.getLocationInWindow(at);
		int bottom = at[1] + sv.getHeight() - sv.getPaddingBottom();
		// where the page's own content ends, and what stands on it: each part as left, top, right, bottom over that end
		int[] in = { 0, 0 };
		for (View v = page; v != sv; v = (View) v.getParent()) {
			in[0] += v.getLeft();
			in[1] += v.getTop();
		}
		int end = in[1] + end(page);
		List<Rect> parts = new ArrayList<Rect>(), touch = new ArrayList<Rect>();
		collect(page, in[0], in[1], sv.getWidth(), dp, parts, touch);
		List<RectF> round = new ArrayList<RectF>(), under = new ArrayList<RectF>();
		for (RectF m : marks) {
			round.add(new RectF(m.left - 4 * dp, m.top - 4 * dp, m.right + 4 * dp, m.bottom + 4 * dp));
			// what is touched stays clear of all the 48 dp on which a finger finds the (?)
			under.add(new RectF(m.left - 9.5f * dp, m.top - 13.5f * dp, m.right + 9.5f * dp, m.bottom + 5.5f * dp));
		}
		// a page shorter than the screen does not scroll: its end stands where it stands
		int room = Math.max(least, sv.getHeight() - sv.getPaddingTop() - sv.getPaddingBottom() - end);
		for (int turn = 0; turn < 40; turn++) {
			int more = Math.max(over(round, parts, at[0], bottom - room - end), over(under, touch, at[0], bottom - room - end));
			if (more <= 0) break;
			room += more;
		}
		return room <= sv.getHeight() - sv.getPaddingTop() - sv.getPaddingBottom() - end ? least : room;
	}

	/** How far up (px) the PARTS, moved by X and Y, must go to come out from under the MARKS. */
	private static int over(List<RectF> marks, List<Rect> parts, int x, int y) {
		int more = 0;
		for (RectF m : marks) for (Rect r : parts)
			if (x + r.right > m.left && x + r.left < m.right && y + r.bottom > m.top && y + r.top < m.bottom) more = Math.max(more, (int) Math.ceil(y + r.bottom - m.top));
		return more;
	}

	private static RectF square(HelpButton h, float left, float dp) {
		int[] at = new int[2];
		h.getLocationInWindow(at);
		float x = at[0] + h.getWidth() - HelpButton.CX * dp - left, y = at[1] + h.getHeight() - HelpButton.CY * dp, r = RobotButton.SIDE * dp / 2;
		return new RectF(x - r, y - r, x + r, y + r);
	}

	/** The (?) that floats over V: the nearest one, in front of it. */
	private static HelpButton helpOver(View v) {
		while (v.getParent() instanceof ViewGroup) {
			ViewGroup p = (ViewGroup) v.getParent();
			if (p instanceof FrameLayout) for (int i = p.indexOfChild(v) + 1; i < p.getChildCount(); i++) if (p.getChildAt(i) instanceof HelpButton) return (HelpButton) p.getChildAt(i);
			v = p;
		}
		return null;
	}

	/** Where the children of PAGE end (px from its top), without the empty views that only fill the screen. */
	private static int end(View page) {
		if (!(page instanceof ViewGroup)) return page.getHeight() - page.getPaddingBottom();
		ViewGroup g = (ViewGroup) page;
		int end = g.getPaddingTop();
		for (int i = 0; i < g.getChildCount(); i++) {
			View c = g.getChildAt(i);
			if (c.getVisibility() == View.GONE) continue;
			ViewGroup.LayoutParams l = c.getLayoutParams();
			if (l instanceof LinearLayout.LayoutParams && ((LinearLayout.LayoutParams) l).weight > 0 && l.height == 0) continue;
			end = Math.max(end, c.getBottom());
		}
		return end;
	}

	/** The texts (line by line) and the drawings of V, which stands at X, Y; what is touched goes to TOUCH. */
	private static void collect(View v, int x, int y, int wide, float dp, List<Rect> to, List<Rect> touch) {
		if (v.getVisibility() != View.VISIBLE || v.getWidth() == 0 || v.getHeight() == 0) return;
		boolean button = v.hasOnClickListeners() && (v.getHeight() <= 72 * dp && v.getWidth() <= wide * 0.6f || v instanceof TextView && v.getBackground() != null); // not the rows as wide as the page
		if (button || v instanceof EditText) {
			touch.add(new Rect(x, y, x + v.getWidth(), y + v.getHeight()));
			return;
		}
		if (v instanceof TextView) {
			TextView t = (TextView) v;
			Layout l = t.getLayout();
			if (l == null || t.getText().length() == 0) return;
			int tx = x + t.getTotalPaddingLeft() - t.getScrollX(), ty = y + t.getTotalPaddingTop();
			for (int i = 0; i < l.getLineCount(); i++)
				if (l.getLineMax(i) > 0) to.add(new Rect(tx + (int) l.getLineLeft(i), ty + l.getLineBaseline(i) + l.getLineAscent(i), tx + (int) Math.ceil(l.getLineRight(i)), ty + l.getLineBaseline(i) + l.getLineDescent(i)));
			android.graphics.drawable.Drawable[] d = t.getCompoundDrawables();
			if (d[2] != null) to.add(new Rect(x + v.getWidth() - t.getCompoundPaddingRight(), y, x + v.getWidth(), y + v.getHeight()));
			return;
		}
		if (!(v instanceof ViewGroup)) {
			if (v.getClass() != View.class) to.add(new Rect(x, y, x + v.getWidth(), y + v.getHeight())); // a plain View is a line or an empty place
			return;
		}
		ViewGroup g = (ViewGroup) v;
		for (int i = 0; i < g.getChildCount(); i++) {
			View c = g.getChildAt(i);
			collect(c, x + c.getLeft() - g.getScrollX(), y + c.getTop() - g.getScrollY(), wide, dp, to, touch);
		}
	}
}
