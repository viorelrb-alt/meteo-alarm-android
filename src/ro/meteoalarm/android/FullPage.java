package ro.meteoalarm.android;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import ro.meteoalarm.android.core.Tr;

/**
 * v3.021 (mockups 2 and 3): a window over the whole screen: back and title at the top, the content
 * scrolled, the buttons fixed at the bottom (they stay above the keyboard).
 */
final class FullPage {
	final Activity a;
	final UiKit k;
	final FrameLayout scrim;
	final LinearLayout head, body, foot;
	final ScrollView scroll;
	private final TextView title, sub;
	private final View foots;

	FullPage(Activity a, UiKit k, int topInset, final Runnable onBack) {
		this.a = a;
		this.k = k;
		scrim = new FrameLayout(a);
		scrim.setBackgroundColor(k.page);
		scrim.setClickable(true);
		LinearLayout all = k.col();
		all.setPadding(0, topInset, 0, 0);
		LinearLayout top = k.row();
		top.setPadding(k.px(14), k.px(8), k.px(14), k.px(6));
		TextView back = k.text("\u2039", 28, k.ink, true);
		back.setGravity(Gravity.CENTER);
		back.setIncludeFontPadding(false);
		back.setBackground(k.round(Glass.disc(k.dark), k.px(24), 0));
		back.setContentDescription(Tr.t("Back", "Înapoi"));
		back.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				onBack.run();
			}
		});
		top.addView(back, new LinearLayout.LayoutParams(k.px(48), k.px(48)));
		head = k.col();
		title = k.text("", 20, k.ink, true);
		sub = k.text("", 14, k.dim, false);
		head.addView(title);
		head.addView(sub);
		top.addView(head, k.weight(12));
		all.addView(top, k.lp(-1, -2, 0));
		scroll = new ScrollView(a);
		body = k.col();
		body.setPadding(k.px(14), 0, k.px(14), k.px(12));
		// A wide screen: the content as wide as a phone, in the middle.
		FrameLayout centre = new FrameLayout(a);
		int w = a.getResources().getDisplayMetrics().widthPixels;
		centre.addView(body, new FrameLayout.LayoutParams(w > k.px(640) ? k.px(640) : -1, -2, Gravity.CENTER_HORIZONTAL));
		scroll.addView(centre, new FrameLayout.LayoutParams(-1, -2));
		all.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
		foot = k.col();
		// room at the right for the (?) button, at the same place as on every page
		foot.setPadding(k.px(14), k.px(6), k.px(HelpButton.ROOM + (Companion.on(a) ? 37 : 0)), k.px(12));
		foot.setMinimumHeight(k.px(HelpButton.ROOM));
		foots = foot;
		all.addView(foot, k.lp(-1, -2, 0));
		scrim.addView(all, new FrameLayout.LayoutParams(-1, -1));
	}

	void title(String t, String s) {
		title.setText(t);
		sub.setText(s);
		sub.setVisibility(s == null || s.length() == 0 ? View.GONE : View.VISIBLE);
	}

	void clear() {
		body.removeAllViews();
		foot.removeAllViews();
	}

	/** The buttons at the bottom, each as wide as its text, at the right, wrapping when needed. */
	void buttons(View... b) {
		UiKit.Wrap w = new UiKit.Wrap(a, k.px(8));
		for (View v : b) w.addView(v);
		foot.addView(w, k.lp(-1, -2, 0));
	}

	TextView button(String t, boolean filled, final Runnable run) {
		TextView v = k.button(t, filled);
		v.setPadding(k.px(20), 0, k.px(20), 0);
		v.setOnClickListener(new View.OnClickListener() {
			public void onClick(View x) {
				run.run();
			}
		});
		return v;
	}

	void attach(FrameLayout root) {
		if (scrim.getParent() != null) ((ViewGroup) scrim.getParent()).removeView(scrim);
		root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
	}

	void detach() {
		k.hideKeys(scrim);
		if (scrim.getParent() != null) ((ViewGroup) scrim.getParent()).removeView(scrim);
	}
}
