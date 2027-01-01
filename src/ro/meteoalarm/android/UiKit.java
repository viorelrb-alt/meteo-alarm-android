package ro.meteoalarm.android;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.280 (Viorel 01.12): the building blocks of the farmer's new pages (the Parcels list, the
 * crops, the split, the records): the app's theme colours, glass cards, pills, round icon
 * buttons, fields with a small label, and the sheet that slides up from the bottom. Touch targets
 * are 48 dp at least.
 */
final class UiKit {
	final Activity a;
	final boolean dark;
	final float dp, ts;
	final int page, ink, dim, accent, onAcc, pastel, onPastel, card, edge, sel, warnY, warnO, warnR, good;

	UiKit(Activity a, boolean dark) {
		this.a = a;
		this.dark = dark;
		dp = a.getResources().getDisplayMetrics().density;
		ts = TextSize.get(a);
		page = Theme.page(dark);
		ink = Theme.ink(dark);
		dim = Theme.dim(dark);
		accent = Theme.accent(dark);
		onAcc = Theme.onAcc(dark);
		pastel = Theme.pastel(dark);
		onPastel = Theme.onPastel(dark);
		card = dark ? mix(page, 0xFFFFFFFF, 0.06f) : Theme.card(false);
		edge = mix(page, ink, dark ? 0.16f : 0.14f);
		sel = mix(page, accent, dark ? 0.18f : 0.12f);
		int[] col = Theme.colors(dark);
		warnY = col[11];
		warnO = col[12];
		warnR = col[13];
		good = dark ? 0xFF4ADE80 : 0xFF15803D;
	}

	int px(float v) {
		return Math.round(v * dp);
	}

	static int mix(int a, int b, float t) {
		int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
		return 0xFF000000 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8 | Math.round(ab + (bb - ab) * t);
	}

	GradientDrawable round(int fill, float r, int stroke) {
		GradientDrawable d = new GradientDrawable();
		d.setColor(fill);
		d.setCornerRadius(r);
		if (stroke != 0) d.setStroke(Math.max(1, px(1)), stroke);
		return d;
	}

	TextView text(String t, float sp, int color, boolean bold) {
		TextView v = new TextView(a);
		v.setText(t);
		v.setTextColor(color);
		v.setTypeface(Fonts.of(a, bold));
		TextSize.size(v, sp, ts);
		return v;
	}

	/** A one-line text that gets smaller (down to 60%) instead of breaking. */
	TextView line(String t, float sp, int color, boolean bold) {
		FitText v = new FitText(a, 1, 0.6f);
		v.setText(t);
		v.setTextColor(color);
		v.setTypeface(Fonts.of(a, bold));
		TextSize.size(v, sp, ts);
		v.one(0.6f);
		return v;
	}

	/** v3.030.06: a label of up to 3 rows whose words are never broken: when one does not fit its room, the size goes down (to 60%). */
	TextView label(String t, float sp, int color) {
		FitText v = new FitText(a, 3, 0.6f);
		v.setText(t);
		v.setTextColor(color);
		v.setTypeface(Fonts.of(a, false));
		TextSize.size(v, sp, ts);
		return v;
	}

	/** A section's title in small capitals. */
	TextView caps(String t) {
		TextView v = text(t.toUpperCase(new java.util.Locale(Tr.lang().equals("us") ? "en" : Tr.lang())), 12, dim, true);
		v.setLetterSpacing(0.08f);
		v.setPadding(px(2), px(16), 0, px(6));
		v.setTag(Columns.KEEP); // a heading stays with what follows it
		if (Build.VERSION.SDK_INT >= 28) v.setAccessibilityHeading(true);
		return v;
	}

	LinearLayout col() {
		LinearLayout l = new LinearLayout(a);
		l.setOrientation(LinearLayout.VERTICAL);
		return l;
	}

	LinearLayout row() {
		LinearLayout l = new LinearLayout(a);
		l.setOrientation(LinearLayout.HORIZONTAL);
		l.setGravity(Gravity.CENTER_VERTICAL);
		return l;
	}

	LinearLayout cardBox() {
		LinearLayout l = col();
		l.setBackground(round(card, px(16), edge));
		l.setPadding(px(14), px(12), px(14), px(12));
		return l;
	}

	LinearLayout.LayoutParams lp(int w, int h, int top) {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w, h);
		l.topMargin = px(top);
		return l;
	}

	LinearLayout.LayoutParams weight(int left) {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		l.leftMargin = px(left);
		return l;
	}

	/** A pill (chip): ON filled in the theme's pastel. */
	TextView pill(String t, boolean on) {
		TextView v = text(t, SMALL_SP, on ? onPastel : ink, on);
		v.setGravity(Gravity.CENTER);
		v.setMinHeight(px(48));
		v.setBackground(inset(round(on ? pastel : 0, px(22), on ? accent : edge)));
		v.setPadding(px(11), 0, px(11), 0);
		v.setSelected(on);
		return v;
	}

	/**
	 * v3.032.03 (Viorel 31.12): the secondary and choice buttons of a window are 20% smaller than the main ones: 40 dp
	 * high and 12.8 sp. The view stays 48 dp high, so the finger's room is the same; only the drawn shape is smaller.
	 */
	static final float SMALL_SP = 12.8f;

	android.graphics.drawable.Drawable inset(android.graphics.drawable.Drawable d) {
		return new android.graphics.drawable.InsetDrawable(d, 0, px(4), 0, px(4));
	}

	/** The smaller shape behind V; its padding stays. */
	void skin(View v, android.graphics.drawable.Drawable d) {
		int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
		v.setBackground(inset(d));
		v.setPadding(l, t, r, b);
	}

	/** Turns a button made like a main one into a secondary one (call after its background is set). */
	TextView small(TextView v, int side) {
		TextSize.size(v, SMALL_SP, ts);
		v.setMinHeight(px(48));
		v.setMinimumHeight(px(48));
		if (v.getBackground() != null) skin(v, v.getBackground());
		v.setPadding(px(side), 0, px(side), 0);
		return v;
	}

	/** A big button: FILLED in the theme's accent, or framed. */
	/** FRONT (maybe translucent) over BACK, as one opaque colour. */
	static int solid(int front, int back) {
		int a = front >>> 24;
		int r = ((front >> 16 & 255) * a + (back >> 16 & 255) * (255 - a)) / 255;
		int g = ((front >> 8 & 255) * a + (back >> 8 & 255) * (255 - a)) / 255;
		int b = ((front & 255) * a + (back & 255) * (255 - a)) / 255;
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	TextView button(String t, boolean filled) {
		// v3.030.06 (Viorel 30.12): the word stays whole: at a large text it gets smaller (to 60%), it is not broken or cut
		TextView v = line(t, 16, filled ? onAcc : ink, true);
		v.setGravity(Gravity.CENTER);
		v.setMinHeight(px(50));
		v.setPadding(px(12), 0, px(12), 0);
		v.setBackground(filled ? round(accent, px(25), 0) : round(Glass.disc(dark), px(25), edge));
		return v;
	}

	/** A row of pills of which one (or none, -1) is picked; PICK gets the index. */
	View chips(final String[] labels, final int on, final Pick pick) {
		Strip hs = new Strip(a, px(8));
		final List<TextView> all = new ArrayList<TextView>();
		for (int k = 0; k < labels.length; k++) {
			final int i = k;
			final TextView t = pill(labels[k], k == on);
			all.add(t);
			t.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					boolean was = t.isSelected();
					for (int j = 0; j < all.size(); j++) restyle(all.get(j), j == i && !was);
					pick.pick(was ? -1 : i);
				}
			});
			hs.add(t);
		}
		return hs;
	}

	/** Pills on one row that moves by itself (the phases, what was seen). v3.032.03: they no longer wrap. */
	Strip chipsWrap(final String[] labels, final boolean[] on, final boolean multi, final Pick pick) {
		Strip w = new Strip(a, px(8));
		final List<TextView> all = new ArrayList<TextView>();
		for (int k = 0; k < labels.length; k++) {
			final int i = k;
			final TextView t = pill(labels[k], on != null && on[k]);
			all.add(t);
			t.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					boolean was = t.isSelected();
					if (multi) restyle(t, !was);
					else for (int j = 0; j < all.size(); j++) restyle(all.get(j), j == i && !was);
					pick.pick(was && !multi ? -1 : i);
				}
			});
			w.add(t);
		}
		return w;
	}

	void restyle(TextView t, boolean on) {
		t.setSelected(on);
		t.setTextColor(on ? onPastel : ink);
		t.setTypeface(Fonts.of(a, on));
		skin(t, round(on ? pastel : 0, px(22), on ? accent : edge));
	}

	interface Pick {
		void pick(int k);
	}

	/** A field: a small label above an input (NUMBER: digits, comma or point), in a rounded box. */
	EditText field(LinearLayout into, String label, String value, String hint, boolean number) {
		LinearLayout b = col();
		b.setBackground(round(card, px(14), edge));
		b.setPadding(px(14), px(8), px(14), px(6));
		b.addView(label(label, 12.5f, dim));
		EditText e = new EditText(a);
		e.setText(value);
		e.setHint(hint);
		e.setTextColor(ink);
		e.setHintTextColor(Glass.alpha(dim, 0.7f));
		e.setTypeface(Fonts.bold(a));
		TextSize.size(e, 18, ts);
		e.setBackground(null);
		e.setPadding(0, px(2), 0, px(4));
		e.setSingleLine(true);
		if (number) e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
		e.setMinHeight(px(40));
		b.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		if (into != null) into.addView(b, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8));
		e.setTag(b);
		return e;
	}

	/** A box like a field that opens something on a tap (a date, a list): LABEL, VALUE and a small RIGHT word. */
	LinearLayout tapBox(String label, String value, String right, View.OnClickListener tap) {
		LinearLayout b = row();
		b.setBackground(round(card, px(14), edge));
		b.setPadding(px(14), px(8), px(14), px(8));
		b.setMinimumHeight(px(56));
		LinearLayout c = col();
		TextView lt = text(label, 12.5f, dim, false);
		lt.setTag("label");
		c.addView(lt);
		TextView v = line(value, 18, ink, true);
		v.setTag("value");
		c.addView(v);
		b.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		if (right != null) {
			TextView rt = text(right, 13, dim, false);
			rt.setTag("right");
			rt.setPadding(px(8), 0, 0, 0); // v2.347: the word does not touch a long value
			b.addView(rt);
		}
		b.setOnClickListener(tap);
		b.setContentDescription(label + ": " + value);
		return b;
	}

	static void setValue(View box, String v) {
		View t = box.findViewWithTag("value");
		if (t instanceof TextView) ((TextView) t).setText(v);
	}

	/** A number from the field (comma or point), NaN when empty or wrong. */
	static double num(EditText e) {
		String s = e.getText().toString().trim().replace(',', '.').replace('−', '-');
		if (s.length() == 0) return Double.NaN;
		try {
			return Double.parseDouble(s);
		} catch (Exception x) {
			return Double.NaN;
		}
	}

	// --- Icons -----------------------------------------------------------------------------------

	/** A round button with icon NAME (48 dp), its background a disc of the theme. */
	View iconBtn(String name, String desc, final Runnable r) {
		final IconView v = new IconView(name, ink);
		v.setContentDescription(desc);
		v.setClickable(true);
		v.setFocusable(true);
		v.setOnClickListener(new View.OnClickListener() {
			public void onClick(View x) {
				r.run();
			}
		});
		v.setLayoutParams(new LinearLayout.LayoutParams(px(48), px(48)));
		return v;
	}

	/** A line icon in the middle of its box (24 units drawn at half the box, or the whole box when small). */
	final class IconView extends View {
		final String name;
		int color, badge;
		boolean disc;

		IconView(String name, int color) {
			super(a);
			this.name = name;
			this.color = color;
		}

		@Override
		protected void onDraw(Canvas c) {
			float w = getWidth(), h = getHeight();
			if (disc) {
				Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
				p.setColor(Glass.disc(dark));
				c.drawCircle(w / 2, h / 2, Math.min(w, h) / 2, p);
			}
			icon(c, name, w / 2f, h / 2f, Math.min(w, h) * (w > px(40) ? 0.5f : 0.9f), isEnabled() ? color : Glass.alpha(dim, 0.5f));
			if (badge > 0) {
				Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
				p.setColor(dark ? 0xFFF2B8B5 : 0xFFB3261E);
				float r = px(8), x = w - px(5), y = px(6);
				c.drawCircle(x, y, r, p);
				p.setColor(dark ? 0xFF1A1A1A : 0xFFFFFFFF);
				p.setTextSize(px(10.5f));
				p.setTypeface(Fonts.bold(a));
				p.setTextAlign(Paint.Align.CENTER);
				c.drawText(String.valueOf(badge), x, y + px(3.8f), p);
			}
		}
	}

	/** Icon NAME (24 × 24 lines) centred at CX, CY, SIZE wide. */
	static void icon(Canvas c, String name, float cx, float cy, float size, int color) {
		// v3.023.03 (Viorel 28.12): the record's kinds that looked like other functions; the drawings are in LineIcon.
		if (name.equals("sprout")) name = "seed"; // sown (the plant is Farmer mode's)
		else if (name.equals("eye")) name = "phase"; // a phase seen (the eye shows the weather)
		else if (name.equals("note")) name = "memo"; // a note (the page with lines is the app's log)
		Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		p.setColor(color);
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeWidth(1.9f);
		p.setStrokeCap(Paint.Cap.ROUND);
		p.setStrokeJoin(Paint.Join.ROUND);
		c.save();
		float s = size / 24f;
		c.translate(cx - 12 * s, cy - 12 * s);
		c.scale(s, s);
		Path h = new Path();
		switch (name) {
		case "back":
			h.moveTo(14.5f, 6); h.lineTo(8.5f, 12); h.lineTo(14.5f, 18);
			break;
		case "x":
			h.moveTo(7, 7); h.lineTo(17, 17); h.moveTo(17, 7); h.lineTo(7, 17);
			break;
		case "check":
			h.moveTo(5, 12.5f); h.lineTo(9.5f, 17); h.lineTo(19, 7.5f);
			break;
		case "plus":
			h.moveTo(12, 5); h.lineTo(12, 19); h.moveTo(5, 12); h.lineTo(19, 12);
			break;
		case "map":
			h.moveTo(3, 6); h.lineTo(9, 3.5f); h.lineTo(15, 6); h.lineTo(21, 3.5f); h.lineTo(21, 18); h.lineTo(15, 20.5f); h.lineTo(9, 18); h.lineTo(3, 20.5f); h.close();
			h.moveTo(9, 3.5f); h.lineTo(9, 18); h.moveTo(15, 6); h.lineTo(15, 20.5f);
			break;
		case "list":
			for (int i = 0; i < 3; i++) {
				h.moveTo(9, 7 + i * 5); h.lineTo(20, 7 + i * 5);
				h.addCircle(4.5f, 7 + i * 5, 0.8f, Path.Direction.CW);
			}
			break;
		case "trash":
			h.moveTo(4, 6.5f); h.lineTo(20, 6.5f);
			h.moveTo(9.5f, 6.5f); h.lineTo(10, 4); h.lineTo(14, 4); h.lineTo(14.5f, 6.5f);
			h.moveTo(6, 6.5f); h.lineTo(7, 20); h.lineTo(17, 20); h.lineTo(18, 6.5f);
			h.moveTo(10, 10); h.lineTo(10.3f, 16.5f); h.moveTo(14, 10); h.lineTo(13.7f, 16.5f);
			break;
		case "move":
			h.moveTo(6, 4); h.lineTo(6, 20);
			h.moveTo(3, 7); h.lineTo(6, 4); h.lineTo(9, 7);
			h.moveTo(3, 17); h.lineTo(6, 20); h.lineTo(9, 17);
			for (int dy = 0; dy < 3; dy++) for (int dx = 0; dx < 2; dx++) h.addCircle(14 + dx * 6, 6 + dy * 6, 0.9f, Path.Direction.CW);
			break;
		case "transfer":
			h.addRoundRect(new RectF(2, 2, 13, 22), 2.5f, 2.5f, Path.Direction.CW);
			h.moveTo(6.5f, 18.5f); h.lineTo(8.5f, 18.5f);
			h.moveTo(16, 9); h.lineTo(22, 9); h.moveTo(20, 7); h.lineTo(22, 9); h.lineTo(20, 11);
			h.moveTo(22, 15); h.lineTo(16, 15); h.moveTo(18, 13); h.lineTo(16, 15); h.lineTo(18, 17);
			break;
		case "pencil":
			h.moveTo(4, 20); h.lineTo(5, 15.5f); h.lineTo(16, 4.5f); h.lineTo(19.5f, 8); h.lineTo(8.5f, 19); h.close();
			h.moveTo(13.5f, 7); h.lineTo(17, 10.5f);
			break;
		case "mountain": // the terrain
			h.moveTo(3, 19); h.lineTo(9.5f, 6); h.lineTo(14, 14); h.lineTo(16.5f, 10); h.lineTo(21, 19); h.close();
			break;
		case "drop": // irrigation
			h.moveTo(12, 3.5f); h.cubicTo(12, 3.5f, 5.5f, 11, 5.5f, 14.5f); h.cubicTo(5.5f, 18.1f, 8.4f, 21, 12, 21); h.cubicTo(15.6f, 21, 18.5f, 18.1f, 18.5f, 14.5f); h.cubicTo(18.5f, 11, 12, 3.5f, 12, 3.5f); h.close();
			break;
		case "gauge": // a rain gauge (measurement)
			h.addRoundRect(new RectF(8, 3, 16, 21), 2.5f, 2.5f, Path.Direction.CW);
			h.moveTo(8, 8); h.lineTo(11, 8); h.moveTo(8, 12); h.lineTo(11, 12); h.moveTo(8, 16); h.lineTo(11, 16);
			break;
		case "spray": // a sprayer (treatment)
			h.addRoundRect(new RectF(6, 9, 14, 21), 2, 2, Path.Direction.CW);
			h.moveTo(8, 9); h.lineTo(8, 6); h.lineTo(12, 6); h.lineTo(12, 9); h.moveTo(12, 7); h.lineTo(15, 7);
			h.addCircle(18, 5, 0.7f, Path.Direction.CW); h.addCircle(19.5f, 8, 0.7f, Path.Direction.CW); h.addCircle(17.5f, 10, 0.7f, Path.Direction.CW);
			break;
		case "split":
			h.addRoundRect(new RectF(3.5f, 4.5f, 20.5f, 19.5f), 2, 2, Path.Direction.CW);
			h.moveTo(12, 4.5f); h.lineTo(12, 7); h.moveTo(12, 9.5f); h.lineTo(12, 12); h.moveTo(12, 14.5f); h.lineTo(12, 17); h.moveTo(12, 19); h.lineTo(12, 19.5f);
			break;
		case "flag": // the parcel made
			h.moveTo(6, 21); h.lineTo(6, 4); h.lineTo(18, 7.5f); h.lineTo(6, 11);
			break;
		case "restore":
			h.addArc(new RectF(4.5f, 4.5f, 19.5f, 19.5f), 200, 290);
			h.moveTo(4, 5.5f); h.lineTo(4.8f, 10); h.lineTo(9.2f, 9);
			break;
		case "today": // a calendar page with a tick
			h.addRoundRect(new RectF(4, 5.5f, 20, 20), 2, 2, Path.Direction.CW);
			h.moveTo(4, 10); h.lineTo(20, 10); h.moveTo(8.5f, 3.5f); h.lineTo(8.5f, 7); h.moveTo(15.5f, 3.5f); h.lineTo(15.5f, 7);
			h.moveTo(9, 15); h.lineTo(11.3f, 17.3f); h.lineTo(15.3f, 13);
			break;
		case "tally": // v3.040: the field count (four strokes and one across)
			for (int i = 0; i < 4; i++) {
				h.moveTo(6 + i * 4, 5); h.lineTo(6 + i * 4, 19);
			}
			h.moveTo(3.5f, 16); h.lineTo(20.5f, 8);
			break;
		case "chart":
			h.moveTo(4, 4); h.lineTo(4, 20); h.lineTo(20, 20);
			h.moveTo(8, 16); h.lineTo(8, 12); h.moveTo(12, 16); h.lineTo(12, 8); h.moveTo(16, 16); h.lineTo(16, 10.5f);
			break;
		default:
			LineIcon.draw(c, p, name, color);
			c.restore();
			return;
		}
		c.drawPath(h, p);
		c.restore();
	}

	// --- The sheet from the bottom -----------------------------------------------------------------

	/** An open sheet over ROOT; close() takes it away. */
	/** v2.348: a window open over a page (its scrim's tag). It stays when the page under it is drawn again. */
	/** v3.030.02: a screen with a band drawn over the top of its pages; the whole windows start under it. */
	interface Banded {
		int bandRoom();
	}

	interface Turn {
		/** The screen may have another size now: arrange the window for it. */
		void turned();
	}

	/** v2.348: empties ROOT for a new page, but keeps the windows open over it (their fields and what was written). */
	static void clearPage(ViewGroup root) {
		for (int i = root.getChildCount() - 1; i >= 0; i--) if (!(root.getChildAt(i).getTag() instanceof Turn)) root.removeViewAt(i);
	}

	/**
	 * v3.030.05 (Viorel 30.12): the scroll of SV put back to Y BEFORE the first frame of a page built again (not
	 * with post, which lets one frame be drawn at the top first); AFTER runs once it is there.
	 */
	static void restoreY(final ScrollView sv, final int y, final Runnable after) {
		if (y <= 0) return;
		sv.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
			public boolean onPreDraw() {
				sv.getViewTreeObserver().removeOnPreDrawListener(this);
				sv.scrollTo(0, y);
				if (after != null) after.run();
				return true;
			}
		});
	}

	static void restoreY(ScrollView sv, int y) {
		restoreY(sv, y, null);
	}

	/** The scroll of the first ScrollView found under V (0 when there is none or it is not shown yet). */
	static int firstY(View v) {
		ScrollView s = firstScroll(v);
		return s != null && s.isAttachedToWindow() ? s.getScrollY() : 0;
	}

	static ScrollView firstScroll(View v) {
		if (v instanceof ScrollView) return (ScrollView) v;
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
			ScrollView s = firstScroll(((ViewGroup) v).getChildAt(i));
			if (s != null) return s;
		}
		return null;
	}

	/** Arranges again the windows open over ROOT. */
	static void turnAll(ViewGroup root) {
		turnAll(root, 0);
	}

	private static void turnAll(ViewGroup root, int depth) {
		for (int i = 0; i < root.getChildCount(); i++) {
			View c = root.getChildAt(i);
			if (c.getTag() instanceof Turn) ((Turn) c.getTag()).turned();
			else if (c instanceof ViewGroup && depth < 3) turnAll((ViewGroup) c, depth + 1); // an activity's own root under the content
		}
	}

	final class Sheet implements Turn {
		final FrameLayout scrim;
		final LinearLayout body;
		final FrameLayout root;
		Runnable onClose;
		/** v2.362: stays at the bottom while the content scrolls (set before show). */
		View footer;
		/** v2.362: one column also on a wide screen (a list to tick). */
		boolean one;
		/**
		 * v3.030.02 (Viorel 30.12): the window takes the whole screen; its title and ✕ stay, its (?) floats at the
		 * bottom right and there is no grip line. Set before show().
		 */
		boolean full;
		/** v3.030.02: what the floating (?) of a full window does instead of the window's own explanation. */
		Runnable help;
		/** v3.030.02: a step-by-step tutorial over this window. */
		Tour tour;
		private View question, about;
		private int waiting;
		private String aboutText, aboutName;
		private int tall;
		private android.view.ViewTreeObserver.OnGlobalLayoutListener fit;
		private View holder;
		private LinearLayout head;
		/** v3.030.02: the buttons of a full window, floating over the end of its content, the (?) above them. */
		private LinearLayout dock;
		private View typing;
		/** v3.010 (Viorel 26.12): the buttons are as wide as their text, at the right, also in a narrow window (Fermier 3.0 windows). */
		boolean compact;
		/** v2.347: a wide screen (sideways or a tablet): columns, and the buttons in the title row. */
		private boolean two;
		private ScrollView scroll;
		private TextView cancel, save;
		private LinearLayout bottom, bottomIn;
		/** What is under the title row of a whole window (v3.032: it keeps to its half beside the robot's phone). */
		private FrameLayout area;
		private int buttonPad;

		Sheet(FrameLayout root, String icon, String title) {
			this.root = root;
			two = a.getResources().getDisplayMetrics().widthPixels >= px(600);
			scrim = new FrameLayout(a);
			scrim.setBackgroundColor(Glass.scrim(dark));
			scrim.setClickable(true);
			body = col();
			body.setBackground(pane());
			body.setPadding(px(18), px(10), px(18), px(18));
			body.setClickable(true);
			scrim.setTag(this);
			// v3.030.04 (Viorel 30.12): no grip line: the window has its \u2715
			LinearLayout top = row();
			if (icon != null) {
				IconView iv = new IconView(icon, accent);
				top.addView(iv, new LinearLayout.LayoutParams(px(28), px(28)));
			}
			FitText t = ((FitText) line(title, 21, ink, true)).title();
			if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
			top.addView(t, weight(icon != null ? 10 : 0));
			View x = new View(a);
			x.setBackground(Glass.closeIcon(dark, dp));
			x.setContentDescription(Tr.t("Close", "Închide"));
			x.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					close();
				}
			});
			// v3.023.03: the window's own (?), left of its ✕
			final String about = SheetHelp.of(icon, title);
			aboutText = about;
			aboutName = title;
			// v3.030.06 (Viorel 30.12): the (?) of the title starts the window's tour when it has one (help), else the text; none: no (?)
			{
				HelpButton q = new HelpButton((android.app.Activity) a, dark);
				question = q;
				final String name = title;
				q.setOnClickListener(new View.OnClickListener() {
					public void onClick(View v) {
						if (help != null) help.run();
						else if (aboutText != null) SheetHelp.show((android.app.Activity) a, dark, name, aboutText);
					}
				});
				top.addView(q, new LinearLayout.LayoutParams(px(48), px(44)));
			}
			top.addView(x, new LinearLayout.LayoutParams(px(44), px(44)));
			LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			tl.bottomMargin = px(10); // the buttons and ✕ must not touch the box under them
			body.addView(top, tl);
			head = top;
			scrim.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					close();
				}
			});
		}

		/**
		 * v3.030.06 (Viorel 30.12): the (?) walks through the zones of the window, one step each (the zones are marked with
		 * Tour.mark). A step whose zone is not on the screen now (an empty list, a hidden row) is left out.
		 */
		void tour(final List<Tour.Step> steps) {
			help = new Runnable() {
				public void run() {
					List<Tour.Step> l = new java.util.ArrayList<Tour.Step>();
					for (Tour.Step st : steps) {
						View z = st.mark == null || st.mark.length() == 0 ? null : Tour.find(scrim, st.mark);
						if (st.mark == null || st.mark.length() == 0 || (z != null && z.isShown())) l.add(st);
					}
					if (l.isEmpty()) {
						if (aboutText != null) SheetHelp.show((android.app.Activity) a, dark, aboutName, aboutText);
						return;
					}
					// v3.030.06: sideways on a phone the window narrows to the left column while the tour runs
					Tour.makeRoom(root);
					if (holder != null && Tour.besideW() > 0) holder.setLayoutParams(place());
					tour = new Tour((android.app.Activity) a, scrim, dark, l, new Tour.Driver() {
						public void prepare(Tour.Step st, Runnable ready) {
							// v3.030.06: the floating buttons and the (?) do not cover the zone a step lights; only the step
							// that explains Save shows them
							floaters(st.mark);
							lift(st.mark);
							ready.run();
						}

						public android.graphics.RectF rect(Tour.Step st, float bottom) {
							return null;
						}

						public void ended() {
							floaters(null);
							unlift();
							giveRoom();
							refill(); // turned while the tour ran
						}
					});
					tour.start(0);
				}
			};
		}

		/** Shows it with CONTENT (scrolls when long). */
		void show(View content) {
			Companion robot = a instanceof android.app.Activity ? Companion.of((android.app.Activity) a) : null;
			if (robot != null) robot.windowOpened();
			if (help == null && aboutText == null && question != null) head.removeView(question);
			// v2.347: as many columns as the width holds, in the form's order
			if (!one && content instanceof LinearLayout) Columns.spread((LinearLayout) content, Math.round(px(270) * Math.max(1f, ts * 0.85f)), px(14));
			ScrollView sv = new ScrollView(a);
			scroll = sv;
			sv.setFillViewport(false);
			inside = content;
			body.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			sv.addView(body);
			mayFill = full;
			full = mayFill && !fits();
			hold();
			scrim.addView(holder, place());
			if (pinned()) bottom.bringToFront();
			root.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			if (!Motion.off(a)) {
				holder.setTranslationY(px(300));
				holder.setAlpha(0);
				holder.animate().translationY(0).alpha(1).setDuration(220).start();
			}
		}

		/** The form, as given to show(). */
		private View inside;
		/** The window may take the whole screen when its form needs it (what "full" was before show). */
		private boolean mayFill;

		private int grown;
		/** Under the form of a sheet: its footer, or Cancel and Save. */
		private LinearLayout foot;

		/** Where the window starts, in its Activity's window (px), also while its form is scrolled. */
		int top() {
			int[] at = new int[2];
			(holder != null ? holder : body).getLocationInWindow(at);
			return at[1];
		}

		/** The window stays clear of the bars, the camera and the band over the page, and of the keyboard. */
		private void watch() {
			if (fit != null) return;
			fit = new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
				public void onGlobalLayout() {
					fit();
				}
			};
			// on the parent: the listener is the same one before and after the window is shown
			root.getViewTreeObserver().addOnGlobalLayoutListener(fit);
		}

		/** Puts the form in its frame: the whole screen, or a sheet (with its footer under it). */
		private void hold() {
			holder = scroll;
			foot = null;
			if (mayFill) watch();
			if (full) holder = whole(scroll);
			else if (footer != null || (mayFill && save != null)) {
				// Cancel and Save stay under the form, in sight also over the keyboard and when the form grows
				LinearLayout box = col();
				foot = col();
				box.setBackground(pane());
				body.setBackground(null);
				foot.setPadding(px(18), px(8), px(18), px(14));
				foot.setClickable(true);
				if (footer != null) foot.addView(footer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
				box.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
				box.addView(foot, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
				holder = box;
			}
		}

		/**
		 * v3.032.03 (Viorel 31.12): a window takes the whole screen only when it needs it. When more than 15 % of the
		 * screen would stay empty, it is a sheet at the bottom, as tall as its content.
		 */
		private boolean fits() {
			android.util.DisplayMetrics d = a.getResources().getDisplayMetrics();
			boolean wide = d.widthPixels >= px(600);
			int any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
			int width = (wide ? Math.min(d.widthPixels - px(32), px(1100)) : d.widthPixels) - px(36);
			int fixed = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
			// Cancel and Save are counted once, wherever they stand now (under the form, in a column of it, or in the title row)
			int shown = 0;
			if (save != null && save.getParent() == head) {
				shown = 1;
				cancel.setVisibility(View.GONE);
				save.setVisibility(View.GONE);
			}
			inside.measure(fixed, any);
			head.measure(fixed, any);
			if (shown > 0) {
				cancel.setVisibility(View.VISIBLE);
				save.setVisibility(View.VISIBLE);
			}
			int need = px(10 + 10 + 18) + head.getMeasuredHeight() + inside.getMeasuredHeight();
			for (android.view.ViewParent up = bottom == null || bottomIn == footer ? null : bottom.getParent(); up instanceof View; up = up.getParent())
				if (up == inside) {
					need -= bottom.getMeasuredHeight() + px(16);
					break;
				}
			if (save != null && !wide) need += px(66);
			if (footer != null) {
				footer.measure(fixed, any);
				need += footer.getMeasuredHeight() + px(22);
			}
			return need <= d.heightPixels * 0.85f;
		}

		private void out(View v) {
			if (v != null && v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
		}

		/** The screen has turned: a window that no longer fills it becomes a sheet, and the other way round; what was written stays. */
		private void refill() {
			if (!mayFill || holder == null || scrim.getParent() == null || (tour != null && tour.active()) || full == !fits()) return;
			View typed = scrim.findFocus();
			final int y = scroll.getScrollY();
			holder.animate().cancel();
			scrim.removeView(holder);
			for (View v : new View[] { cancel, save, bottom, footer, scroll, head }) out(v);
			if (full) {
				about = null;
				dock = null;
				area = null;
				scrim.setBackgroundColor(Glass.scrim(dark));
				body.setBackground(pane());
				if (question != null && (help != null || aboutText != null)) head.addView(question, head.getChildCount() - 1, new LinearLayout.LayoutParams(px(48), px(44)));
			}
			body.addView(head, 0, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			scroll.setTranslationY(0);
			scroll.setAlpha(1);
			full = !full;
			hold();
			scrim.addView(holder, place());
			if (pinned()) bottom.bringToFront();
			if (typed != null) typed.requestFocus();
			if (y > 0) scroll.post(new Runnable() {
				public void run() {
					scroll.scrollTo(0, y);
				}
			});
		}

		private android.graphics.drawable.Drawable pane() {
			android.graphics.drawable.GradientDrawable g = Glass.paneBg(dark, px(26), dp);
			g.setColor(page); // v2.347 (Viorel's rule): opaque, the parcel's page no longer shows through the form
			return g;
		}

		/** v3.030.02: the title row on top, the content scrolling under it, the (?) floating over its bottom right. */
		private View whole(ScrollView sv) {
			body.removeView(head);
			if (question != null) head.removeView(question);
			body.setBackground(null);
			scrim.setBackgroundColor(page);
			LinearLayout box = col();
			box.setClickable(true);
			LinearLayout top = col();
			top.setPadding(px(18), px(8), px(18), 0);
			top.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			box.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			area = new FrameLayout(a);
			area.addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			box.addView(area, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
			// v3.030.02 (Viorel 30.12): no white strip under the buttons: they float, the content passes under them
			dock = col();
			dock.setPadding(px(18), px(6), px(18), px(10));
			if (footer != null) {
				dock.addView(footer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
				if (!backed) solid(footer);
			}
			if (cancel != null && !backed) solid(cancel);
			backed = true;
			area.addView(dock, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
			if (aboutText != null || help != null) about = HelpButton.add((android.app.Activity) a, area, dark, new View.OnClickListener() {
				public void onClick(View v) {
					hideKeys(scrim);
					if (help != null) help.run();
					else SheetHelp.show((android.app.Activity) a, dark, aboutName, aboutText);
				}
			});
			roomed = false;
			EndRoom.keep(sv, body, dock, null);
			return box;
		}

		/** The form has its first room at the end; EndRoom keeps it from then on. */
		private boolean roomed;

		private void fit() {
			if (scrim.getParent() == null || scrim.getHeight() == 0) return;
			android.view.WindowInsets in = Build.VERSION.SDK_INT >= 23 ? scrim.getRootWindowInsets() : null;
			int l = 0, t = 0, r = 0, b = 0;
			boolean keys = false;
			int[] at = new int[2];
			scrim.getLocationInWindow(at);
			View decor = scrim.getRootView();
			if (in != null) {
				int il, it, ir, ib;
				if (Build.VERSION.SDK_INT >= 30) {
					android.graphics.Insets s = in.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout()),
							ime = in.getInsets(android.view.WindowInsets.Type.ime());
					il = s.left;
					it = s.top;
					ir = s.right;
					ib = Math.max(s.bottom, ime.bottom);
					keys = in.isVisible(android.view.WindowInsets.Type.ime());
				} else {
					il = in.getSystemWindowInsetLeft();
					it = in.getSystemWindowInsetTop();
					ir = in.getSystemWindowInsetRight();
					ib = in.getSystemWindowInsetBottom();
				}
				l = Math.max(0, il - at[0]);
				t = Math.max(0, it - at[1]);
				r = Math.max(0, at[0] + scrim.getWidth() - (decor.getWidth() - ir));
				b = Math.max(0, at[1] + scrim.getHeight() - (decor.getHeight() - ib));
			}
			if (a instanceof Banded) t = Math.max(t, ((Banded) a).bandRoom() - at[1]);
			if (l != scrim.getPaddingLeft() || t != scrim.getPaddingTop() || r != scrim.getPaddingRight() || b != scrim.getPaddingBottom()) scrim.setPadding(l, t, r, b);
			if (Build.VERSION.SDK_INT < 30) {
				int h = scrim.getHeight();
				tall = Math.max(tall, h);
				keys = tall - h > px(150);
			}
			if (about != null && (about.getVisibility() == View.GONE) != keys) about.setVisibility(keys ? View.GONE : View.VISIBLE);
			int under = lift();
			// the field being typed in comes up over the floating buttons
			final View f = keys && under > 0 ? scroll.findFocus() : null;
			if (f != null && f != typing) scroll.post(new Runnable() {
				public void run() {
					if (!f.isShown()) return;
					android.graphics.Rect box = new android.graphics.Rect();
					f.getDrawingRect(box);
					scroll.offsetDescendantRectToMyCoords(f, box);
					int over = box.bottom - (scroll.getHeight() - dock.getHeight());
					if (over > 0) scroll.scrollBy(0, over);
				}
			});
			typing = f;
			// v3.032.03: the form has grown past the screen: the window takes all of it
			// (asked once for each height: fits() itself asks for a new layout)
			boolean other = grown != body.getHeight();
			grown = body.getHeight();
			if (other && !full && !keys && scroll.getHeight() > 0 && body.getHeight() > scroll.getHeight() && !(tour != null && tour.active()) && !fits()) scrim.post(new Runnable() {
				public void run() {
					if (!full) turned();
				}
			});
		}

		/** v3.030.02: the (?) stands over the floating buttons and the content's end scrolls up over both. Returns the buttons' height. */
		private int lift() {
			if (dock == null) return 0;
			int w = scrim.getWidth() > 0 ? scrim.getWidth() - scrim.getPaddingLeft() - scrim.getPaddingRight() : a.getResources().getDisplayMetrics().widthPixels;
			if (Tour.robotSide()) w = Tour.besideW();
			dock.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
			int h = dock.getMeasuredHeight() > dock.getPaddingTop() + dock.getPaddingBottom() ? dock.getMeasuredHeight() : 0;
			if (about != null) {
				FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) about.getLayoutParams();
				if (l.bottomMargin != h) {
					l.bottomMargin = h;
					about.setLayoutParams(l);
				}
			}
			int end = h + (aboutText != null || help != null ? px(HelpButton.SIZE + 8) : h > 0 ? 0 : px(18));
			// v3.031: while a tour (or its lift) has added room under the page, the window does not take it away on the next layout
			if (roomed && body.getPaddingBottom() > 0) return h; // v3.040.03: EndRoom has measured the end of the form
			roomed = true;
			if (body.getPaddingBottom() != end && lifted == null && !Tour.holds(body)) body.setPadding(body.getPaddingLeft(), body.getPaddingTop(), body.getPaddingRight(), end);
			return h;
		}

		/** A see-through button gets the page's colour behind it, so nothing shows through its words. */
		private void solid(View v) {
			if (v instanceof TextView && v.getBackground() != null) {
				int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
				v.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[] { round(page, px(25), 0), v.getBackground() }));
				v.setPadding(l, t, r, b);
			} else if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) solid(((ViewGroup) v).getChildAt(i));
		}

		/** Back while a tutorial runs over the window: only the tutorial leaves. */
		boolean endTour() {
			if (tour == null || !tour.active()) return false;
			tour.end();
			return true;
		}

		/** The window's width and place for the screen as it is now. */
		private FrameLayout.LayoutParams place() {
			android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
			two = dm.widthPixels >= px(600) && Tour.besideW() == 0; // narrowed beside a tour: Cancel and Save go down
			// a phone on its side: less empty room, so more of the form shows
			boolean low = dm.heightPixels < px(520);
			if (full) {
				// room at the end, so the last row (Save too) comes up over the floating (?)
				((LinearLayout.LayoutParams) head.getLayoutParams()).bottomMargin = px(low ? 2 : 8);
				arrange();
				lift();
				// v3.030.06: a phone sideways, a tour runs: the window keeps to the left column, the card has the right one
				if (area != null) Tour.half(area);
				if (Tour.robotSide()) Tour.head(head);
				else if (Tour.besideW() > 0) return new FrameLayout.LayoutParams(Tour.besideW(), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.LEFT);
				return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
			}
			body.setPadding(px(18), px(low ? 6 : 10), px(18), px(18));
			((LinearLayout.LayoutParams) head.getLayoutParams()).bottomMargin = px(low ? 4 : 10);
			arrange();
			if (pinned()) {
				bottom.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
				body.setPadding(body.getPaddingLeft(), body.getPaddingTop(), body.getPaddingRight(), bottom.getMeasuredHeight() + px(4));
				bottom.bringToFront();
			} else if (foot != null && footer == null && !two) body.setPadding(body.getPaddingLeft(), body.getPaddingTop(), body.getPaddingRight(), px(8));
			if (foot != null && footer == null) foot.setVisibility(two || pinned() ? View.GONE : View.VISIBLE);
			FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(two ? Math.min(dm.widthPixels - px(32), px(1100)) : Math.min(dm.widthPixels, px(600)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
			sl.topMargin = low ? px(4) : two ? px(8) : px(40);
			if (Tour.besideW() > 0) {
				sl.width = Math.min(sl.width, Tour.besideW());
				sl.gravity = Gravity.BOTTOM | Gravity.LEFT;
				sl.leftMargin = Tour.insetLeft();
			}
			return sl;
		}

		@Override
		public void turned() {
			refill();
			if (holder != null) holder.setLayoutParams(place());
		}

		/** Cancel and Save in the title row on a wide screen, else at the bottom. */
		private void arrange() {
			if (save == null) return;
			for (View v : new View[] { cancel, save, bottom }) if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v);
			bottom.setPadding(0, 0, 0, 0);
			int pad = px(22); // v3.031: always each as wide as its text, in every window
			cancel.setPadding(pad, cancel.getPaddingTop(), pad, cancel.getPaddingBottom());
			save.setPadding(pad, save.getPaddingTop(), pad, save.getPaddingBottom());
			if (two) {
				LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				l.rightMargin = px(10);
				head.addView(cancel, head.getChildCount() - 1, l);
				head.addView(save, head.getChildCount() - 1, new LinearLayout.LayoutParams(l));
			} else {
				// v3.030.02: in a whole window too the buttons are only as wide as their words
				bottom.setOrientation(LinearLayout.HORIZONTAL);
				// v3.031 (Viorel 30.12): the buttons of every window are only as wide as their words, at the right
				bottom.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
				LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				cl.rightMargin = px(10);
				bottom.addView(cancel, cl);
				bottom.addView(save, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
				stack(bottom);
				if (pinned()) {
					// v3.032: a low screen shared with the robot's phone: Cancel and Save stay in sight, the form passes under them
					if (!backed) solid(cancel);
					backed = true;
					bottom.setPadding(px(18), px(6), px(18), px(10));
					FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(Tour.besideW(), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.LEFT);
					fl.leftMargin = Tour.insetLeft();
					scrim.addView(bottom, fl);
				} else if (dock != null && bottomIn != footer) dock.addView(bottom, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0));
				else if (foot != null && bottomIn != footer) foot.addView(bottom, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0));
				else bottomIn.addView(bottom, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 16));
			}
		}

		private boolean backed;

		/** The buttons float over a window that is not a whole page, beside the robot's phone. */
		private boolean pinned() {
			return save != null && !full && footer == null && Tour.robotSide() && scrim != null;
		}

		/** v3.030.02: buttons that do not fit side by side at a very large text stand one under the other, no word broken. */
		private void stack(LinearLayout row) {
			row.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
			if (row.getMeasuredWidth() <= (Tour.besideW() > 0 ? Tour.besideW() : a.getResources().getDisplayMetrics().widthPixels) - px(36)) return;
			row.setOrientation(LinearLayout.VERTICAL);
			row.setGravity(Gravity.END);
			for (int i = 1; i < row.getChildCount(); i++) ((LinearLayout.LayoutParams) row.getChildAt(i).getLayoutParams()).topMargin = px(8);
			((LinearLayout.LayoutParams) row.getChildAt(0).getLayoutParams()).rightMargin = 0;
		}

		/** The Save button (after buttons()). */
		TextView saveButton() {
			return save;
		}

		/** v3.030.02: how far the content is scrolled, and back there (a window built again stays where it was). */
		int scrollY() {
			return waiting > 0 ? waiting : scroll == null ? 0 : scroll.getScrollY();
		}

		void stay(final int y) {
			holder.animate().cancel();
			holder.setTranslationY(0);
			holder.setAlpha(1);
			if (y <= 0) return;
			waiting = y; // built again before it was drawn, it still knows the place
			scroll.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
				public boolean onPreDraw() {
					scroll.getViewTreeObserver().removeOnPreDrawListener(this);
					scroll.scrollTo(0, y);
					waiting = 0;
					return true;
				}
			});
		}

		/**
		 * Upright on a phone the card takes the lower half: a tall zone is brought up so its top is at the top of the
		 * window's scroll and the card does not hide the part that matters (v3.030.06).
		 */
		private void lift(String mark) {
			if (mark == null || mark.length() == 0 || Tour.besideW() > 0 || a.getResources().getConfiguration().screenWidthDp >= 600) return;
			View z = Tour.find(scrim, mark);
			if (z == null || !z.isShown()) return;
			android.widget.ScrollView sv = null;
			for (android.view.ViewParent p = z.getParent(); p != null && sv == null; p = p.getParent()) if (p instanceof android.widget.ScrollView) sv = (android.widget.ScrollView) p;
			if (sv == null) return;
			// room under the content, so that even the last zone can come up under the title
			final View child = sv.getChildAt(0);
			if (child != null) {
				if (lifted == null) {
					lifted = child;
					liftedPad = child.getPaddingBottom();
				}
				int want = liftedPad + a.getResources().getDisplayMetrics().heightPixels / 2;
				if (child.getPaddingBottom() != want) child.setPadding(child.getPaddingLeft(), child.getPaddingTop(), child.getPaddingRight(), want);
			}
			final android.widget.ScrollView s2 = sv;
			final View z2 = z;
			Runnable go = new Runnable() {
				public void run() {
					int[] zl = new int[2], sl = new int[2];
					z2.getLocationInWindow(zl);
					s2.getLocationInWindow(sl);
					s2.scrollTo(0, Math.max(0, s2.getScrollY() + (zl[1] - sl[1]) - px(8)));
				}
			};
			s2.post(go);
			s2.postDelayed(go, 80);
		}

		private View lifted;
		private int liftedPad;

		private void unlift() {
			if (lifted != null) lifted.setPadding(lifted.getPaddingLeft(), lifted.getPaddingTop(), lifted.getPaddingRight(), liftedPad);
			lifted = null;
		}

		/** What floats over the end of the window while a tour runs (a probe reads it): the buttons, the footer, the (?). */
		final List<View> floating = new java.util.ArrayList<View>();

		private boolean inside(View z, View parent) {
			for (View v = z; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) if (v == parent) return true;
			return false;
		}

		/**
		 * The buttons floating at the bottom, the footer and the (?) are hidden (keeping the room) while a step lights a zone,
		 * except the one that holds the zone (MARK; null: the tour is over, all show).
		 */
		private void floaters(String mark) {
			View z = mark == null || mark.length() == 0 ? null : Tour.find(scrim, mark);
			floating.clear();
			if (dock != null && bottom != null && bottom.getParent() == dock) floating.add(bottom);
			if (dock != null && footer != null && footer.getParent() == dock) floating.add(footer);
			if (about != null) floating.add(about);
			Tour.floatsProbe = floating;
			for (View f : floating) f.setVisibility(mark == null || (z != null && inside(z, f)) ? View.VISIBLE : View.INVISIBLE);
		}

		/** The tour is over: the window has its width again (v3.030.06). */
		private void giveRoom() {
			boolean was = Tour.besideW() > 0;
			Tour.giveBack();
			if (was && holder != null) holder.setLayoutParams(place());
		}

		void close() {
			if (tour != null) {
				tour.drop();
				Tour.giveBack();
			}
			if (fit != null && scrim.getViewTreeObserver().isAlive()) scrim.getViewTreeObserver().removeOnGlobalLayoutListener(fit);
			hideKeys(scrim);
			root.removeView(scrim);
			if (onClose != null) onClose.run();
		}

		boolean open() {
			return scrim.getParent() != null;
		}

		/** Cancel and Save at the bottom; SAVE runs on Save. */
		void buttons(LinearLayout into, String saveLabel, final Runnable run) {
			bottomIn = into;
			bottom = row();
			cancel = button(Tr.t("Cancel", "Renunță"), false);
			cancel.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					close();
				}
			});
			// Viorel 30.12: matte also over a list: the Cancel pill is one solid colour (the veil laid on the page's)
			cancel.setBackground(round(UiKit.solid(Glass.disc(dark), page), px(25), edge));
			save = button(saveLabel, true);
			Tour.mark(save, "save");
			save.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					run.run();
				}
			});
			buttonPad = cancel.getPaddingLeft();
			arrange(); // show() places them again, once it knows the screen
		}
	}

	void hideKeys(View v) {
		android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
		if (im != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
	}

	/**
	 * v3.032.03 (Viorel 31.12): the secondary buttons of a window stand on one row. When they do not fit, the row moves
	 * on by itself (AutoScroll, as the warnings on the main screen) and can be pushed with the finger. The chosen one
	 * is in sight when the window opens.
	 */
	static final class Strip extends HorizontalScrollView {
		final LinearLayout row;
		private final int gap;
		private final AutoScroll auto;
		private boolean placed;

		Strip(android.content.Context c, int gap) {
			super(c);
			this.gap = gap;
			row = new LinearLayout(c);
			row.setGravity(Gravity.CENTER_VERTICAL);
			setHorizontalScrollBarEnabled(false);
			addView(row);
			auto = AutoScroll.attach(this, row);
		}

		void add(View v) {
			// not setSingleLine: that replaces the least height (48 dp) with "one line" and the button comes out flat
			if (v instanceof TextView) ((TextView) v).setMaxLines(1);
			LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			if (row.getChildCount() > 0) l.leftMargin = gap;
			row.addView(v, l);
		}

		View item(int i) {
			return row.getChildAt(i);
		}

		/** A tap on a button stops the movement too, not only a touch between the buttons. */
		@Override
		public boolean dispatchTouchEvent(android.view.MotionEvent e) {
			auto.touched();
			return super.dispatchTouchEvent(e);
		}

		@Override
		protected void onLayout(boolean changed, int l, int t, int r, int b) {
			super.onLayout(changed, l, t, r, b);
			if (placed || getWidth() == 0) return;
			placed = true;
			for (int i = 0; i < row.getChildCount(); i++)
				if (row.getChildAt(i).isSelected()) {
					show(row.getChildAt(i));
					break;
				}
		}

		/** Brings an item of this row into sight. */
		void show(View v) {
			int l = v.getLeft(), r = v.getRight(), x = getScrollX(), room = getWidth();
			if (room <= 0) return;
			if (l < x) scrollTo(l, 0);
			else if (r > x + room) scrollTo(Math.min(l, r - room), 0);
		}

		/** V, wherever it is, into sight in the rows that hold it (a tutorial explains it). */
		static void reveal(View v) {
			for (View c = v; c.getParent() instanceof View; c = (View) c.getParent()) {
				View p = (View) c.getParent();
				// c is an item of a row when its parent is the row of a Strip
				if (p.getParent() instanceof Strip && ((Strip) p.getParent()).row == p) ((Strip) p.getParent()).show(c);
			}
		}
	}

	/** Views laid out left to right, wrapping to the next line. */
	static final class Wrap extends ViewGroup {
		private final int gap;

		Wrap(android.content.Context c, int gap) {
			super(c);
			this.gap = gap;
		}

		@Override
		protected void onMeasure(int wm, int hm) {
			int max = MeasureSpec.getSize(wm), x = 0, y = 0, lineH = 0;
			for (int k = 0; k < getChildCount(); k++) {
				View v = getChildAt(k);
				v.measure(MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
				if (x > 0 && x + v.getMeasuredWidth() > max) {
					x = 0;
					y += lineH + gap;
					lineH = 0;
				}
				x += v.getMeasuredWidth() + gap;
				lineH = Math.max(lineH, v.getMeasuredHeight());
			}
			setMeasuredDimension(max, y + lineH);
		}

		@Override
		protected void onLayout(boolean ch, int l, int t, int r, int b) {
			int max = r - l, x = 0, y = 0, lineH = 0;
			for (int k = 0; k < getChildCount(); k++) {
				View v = getChildAt(k);
				int w = v.getMeasuredWidth(), h = v.getMeasuredHeight();
				if (x > 0 && x + w > max) {
					x = 0;
					y += lineH + gap;
					lineH = 0;
				}
				v.layout(x, y, x + w, y + h);
				x += w + gap;
				lineH = Math.max(lineH, h);
			}
		}
	}

	/** A small square of colour (a subparcel's crop). */
	View swatch(final int color, final String label) {
		View v = new View(a) {
			@Override
			protected void onDraw(Canvas c) {
				Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
				p.setColor(color);
				float s = Math.min(getWidth(), getHeight());
				c.drawRoundRect(new RectF((getWidth() - s) / 2, (getHeight() - s) / 2, (getWidth() + s) / 2, (getHeight() + s) / 2), s * 0.25f, s * 0.25f, p);
				if (label != null) {
					p.setColor(0xFF1A1A1A);
					p.setTypeface(Fonts.bold(a));
					p.setTextSize(s * 0.36f);
					p.setTextAlign(Paint.Align.CENTER);
					c.drawText(label, getWidth() / 2f, getHeight() / 2f + s * 0.13f, p);
				}
			}
		};
		v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
		return v;
	}
}
