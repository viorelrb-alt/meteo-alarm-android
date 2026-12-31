package ro.meteoalarm.android;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Layout;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupWindow;
import android.widget.TextView;

/**
 * The text size of the pages (Ajutor, Cutremure, Despre, Ce e nou) and of the ⚙︎ menu bubbles
 * (Viorel 2026-11-04, v2.10): one setting saved on the device, 80–180 %, set with a bar like the
 * brightness one. On a tablet the menus start 11 % larger (30 % in v2.10, 17 % in v2.20).
 */
final class TextSize {
	static final float MIN = 0.8f, MAX = 1.8f;

	private TextSize() {
	}

	static float get(Context c) {
		return Math.max(MIN, Math.min(MAX, Widget.prefs(c).getFloat("textScale", 1f)));
	}

	static void set(Context c, float s, boolean save) {
		s = Math.max(MIN, Math.min(MAX, s));
		Widget.prefs(c).edit().putFloat("textScale", s).apply();
		if (save) Log.i(c, "GEST", "mărimea textului " + Math.round(s * 100) + "%");
	}

	/** The bar's position 0–1 for scale S, and back. */
	static float pos(float s) {
		return (s - MIN) / (MAX - MIN);
	}

	static float scale(float pos) {
		return MIN + Math.max(0, Math.min(1, pos)) * (MAX - MIN);
	}

	/** A tablet: at least 600 dp on the short side. */
	static boolean tablet(Context c) {
		return c.getResources().getConfiguration().smallestScreenWidthDp >= 600;
	}

	/** Sets T's size to BASE sp times S and remembers BASE (for set(ViewGroup…) later). */
	static void size(TextView t, float base, float s) {
		t.setTag(R.id.widget_root, base);
		t.setTextSize(base * s);
	}

	/** The one size of the small notes and sources, in dp: neither "Aa" nor the phone's font size changes it. */
	static final float NOTE = 11f;
	/** A small note takes at most this many rows; the rest is cut with "…" and shown by a tap. */
	static final int NOTE_ROWS = 3;
	/** How long the bubble with the whole note stays. */
	static final long NOTE_BUBBLE_MS = 4000;

	/**
	 * A small note or source (Viorel 31.12): information that takes little room. One size everywhere (NOTE,
	 * whatever SP the caller's layout was drawn with), at most NOTE_ROWS rows; cut with "…", a tap shows it whole.
	 */
	static <T extends TextView> T fixed(T t, float sp) {
		t.setTag(R.id.widget_root, null);
		if (t instanceof FitText) ((FitText) t).keepSize(NOTE_ROWS);
		t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, NOTE);
		t.setMaxLines(NOTE_ROWS);
		t.setEllipsize(TextUtils.TruncateAt.END);
		if (t.getTag(R.id.note_watch) == null) {
			t.setTag(R.id.note_watch, Boolean.TRUE);
			t.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
				public void onLayoutChange(View v, int l, int top, int r, int b, int ol, int ot, int or, int ob) {
					watch((TextView) v);
				}
			});
		}
		return t;
	}

	/** Is T cut with "…"? */
	static boolean cut(TextView t) {
		Layout l = t.getLayout();
		if (l == null || l.getLineCount() == 0) return false;
		int rows = t.getMaxLines() > 0 ? Math.min(l.getLineCount(), t.getMaxLines()) : l.getLineCount();
		return l.getLineCount() > rows || l.getEllipsisCount(rows - 1) > 0;
	}

	/** A cut note answers a tap; a whole one leaves the tap to what is under it. */
	private static void watch(TextView t) {
		if (cut(t)) {
			t.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					bubble((TextView) v);
				}
			});
		} else if (t.hasOnClickListeners()) {
			t.setOnClickListener(null);
			t.setClickable(false);
		}
	}

	/** The whole note in a bubble over it, gone after NOTE_BUBBLE_MS or at a tap. */
	static PopupWindow bubble(TextView t) {
		Context c = t.getContext();
		float dp = c.getResources().getDisplayMetrics().density;
		int screen = c.getResources().getDisplayMetrics().widthPixels;
		TextView w = new TextView(c);
		w.setText(t.getText());
		w.setTypeface(t.getTypeface());
		w.setTextSize(TypedValue.COMPLEX_UNIT_DIP, NOTE);
		w.setTextColor(0xFFFFFFFF);
		w.setPadding((int) (12 * dp), (int) (9 * dp), (int) (12 * dp), (int) (9 * dp));
		GradientDrawable bg = new GradientDrawable();
		bg.setColor(0xF2222B36);
		bg.setCornerRadius(12 * dp);
		bg.setStroke(Math.max(1, (int) dp), 0x66FFFFFF);
		w.setBackground(bg);
		int width = Math.min(screen - (int) (24 * dp), (int) (340 * dp));
		w.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
		final PopupWindow p = new PopupWindow(w, w.getMeasuredWidth(), w.getMeasuredHeight());
		p.setOutsideTouchable(true);
		p.setBackgroundDrawable(new ColorDrawable(0));
		w.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				p.dismiss();
			}
		});
		int[] at = new int[2];
		t.getLocationInWindow(at);
		int x = Math.max((int) (12 * dp), Math.min(at[0], screen - (int) (12 * dp) - w.getMeasuredWidth()));
		int y = at[1] - w.getMeasuredHeight() - (int) (6 * dp);
		if (y < (int) (32 * dp)) y = at[1] + t.getHeight() + (int) (6 * dp);
		p.showAtLocation(t, Gravity.NO_GRAVITY, x, y);
		t.postDelayed(new Runnable() {
			public void run() {
				if (p.isShowing()) p.dismiss();
			}
		}, NOTE_BUBBLE_MS);
		t.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
			public void onViewAttachedToWindow(View v) {
			}

			public void onViewDetachedFromWindow(View v) {
				if (p.isShowing()) p.dismiss();
				v.removeOnAttachStateChangeListener(this);
			}
		});
		return p;
	}

	/** Every text under V sized with size(): BASE times S. */
	static void apply(View v, float s) {
		if (v instanceof TextView) {
			Object b = v.getTag(R.id.widget_root);
			if (b instanceof Float) ((TextView) v).setTextSize((Float) b * s);
		}
		if (v instanceof ViewGroup) {
			ViewGroup g = (ViewGroup) v;
			for (int k = 0; k < g.getChildCount(); k++) apply(g.getChildAt(k), s);
		}
	}
}
