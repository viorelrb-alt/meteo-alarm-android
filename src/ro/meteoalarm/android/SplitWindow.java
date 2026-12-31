package ro.meteoalarm.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.021 (Viorel 28.12, mockups 3, 3b, 4, 5 and 6): the parcel split on a window of its own. Each
 * part gets first an outline from its area (slices along the length or the width, the last part is
 * the rest), then exactly: points moved with the finger, typed, or taken with the phone. The crop
 * now and the next one, delete and split again. Nothing is kept until Save.
 */
final class SplitWindow {
	interface Host {
		/** Closed without saving. */
		void cancelled();

		/** The new state of the parcel. */
		void saved(Crops.State st);
	}

	private static final int SETUP = 0, PART = 1, PARTS = 2;
	private static final int[] PASTEL = { 0xFFF4DF8E, 0xFFB9DB9A, 0xFFA9CDEE, 0xFFEFBFA0, 0xFFD6C3EA, 0xFFBFE3D9 };
	private static final int MAX_POINTS = 12;

	private static final class Part {
		Crops.Sub sub = new Crops.Sub();
		/** lat, lon pairs; null: not defined yet. */
		double[] poly;
		/** The area typed (NaN: none, or the part was shaped by hand). */
		double typed = Double.NaN;
		boolean hand;
		EditText field;
		TextView label, unit, dots, rest, title;
	}

	private final FarmActivity act;
	private final UiKit k;
	private final FullPage page;
	private final Host host;
	private final String name;
	private final double[] parcel;
	private final Crops.State st0;
	private final SplitShape.Plane plane;
	/** The parcel's area as the farmer knows it (declared or measured), and as its outline measures. */
	private final double total, measured;

	/** The parts that stay as they are, and those being defined on the region. */
	private final List<Part> kept = new ArrayList<Part>(), draft = new ArrayList<Part>();
	private double[] region;
	/** The parts as they were before "Split again" (back gives them up again). */
	private List<Part> before;
	private boolean lengthwise = true;
	private int view, backTo;
	private Part open;
	private boolean typing, showFields, geometry;
	private int pick = -1;
	private String freed = "";
	/** The part whose area was last typed and the neighbour that took the difference of a move. */
	private String moved = "";

	private LinearLayout controls, summary, messages;
	private Sketch sketch;
	private TextView save;
	private UiKit.Sheet sheet;

	private boolean gpsWanted;
	private LocationListener gpsListener;
	private double fixLat = Double.NaN, fixLon;
	private float fixAcc;
	private long fixAt;
	private LinearLayout gpsBox;

	SplitWindow(FarmActivity act, UiKit k, int topInset, String name, double[] parcel, Crops.State state, Host host) {
		this.act = act;
		this.k = k;
		this.host = host;
		this.name = name;
		this.parcel = parcel.clone();
		this.st0 = state.copy();
		plane = new SplitShape.Plane(parcel);
		measured = Crops.hectares(parcel);
		total = !Double.isNaN(state.declared) ? state.declared : measured;
		page = new FullPage(act, k, topInset, new Runnable() {
			public void run() {
				if (!back()) SplitWindow.this.host.cancelled();
			}
		});
		List<double[]> pieces = Crops.pieces(parcel, state);
		if (state.split() && pieces.size() == state.subs.size()) {
			for (int i = 0; i < pieces.size(); i++) {
				Part p = new Part();
				p.sub = state.copy().subs.get(i);
				p.poly = pieces.get(i).clone();
				kept.add(p);
			}
			view = PARTS;
		} else {
			setup(parcel.clone(), 2);
			draft.get(0).sub = state.copy().subs.get(0);
		}
		draw();
	}

	void attach(FrameLayout root) {
		page.attach(root);
		if (gpsWanted) gpsStart();
	}

	void detach() {
		gpsStop();
		page.detach();
	}

	/** Back inside the window; false: the window itself closes. */
	boolean back() {
		if (sheet != null && sheet.open()) {
			sheet.close();
			return true;
		}
		if (view == PART) {
			leavePart();
			return true;
		}
		if (view == SETUP && before != null) {
			kept.clear();
			kept.addAll(before);
			before = null;
			draft.clear();
			freed = "";
			view = PARTS;
			draw();
			return true;
		}
		if (view == SETUP && !kept.isEmpty()) {
			draft.clear();
			freed = "";
			view = PARTS;
			draw();
			return true;
		}
		return false;
	}

	private List<Part> all() {
		List<Part> l = new ArrayList<Part>(kept);
		l.addAll(draft);
		return l;
	}

	/** A new set of COUNT parts over ON. */
	private void setup(double[] on, int count) {
		region = on;
		draft.clear();
		for (int i = 0; i < count; i++) draft.add(newPart());
		view = SETUP;
	}

	private Part newPart() {
		Part p = new Part();
		p.sub.code = 'A';
		for (char c = 'A'; c < 'A' + Crops.MAX_PARTS; c++) {
			boolean used = false;
			for (Part q : all()) if (q.sub.code == c) used = true;
			if (!used) {
				p.sub.code = c;
				break;
			}
		}
		return p;
	}

	// --- Areas -------------------------------------------------------------------------------------

	/** The area of an outline, on the parcel's known area. */
	private double haOf(double[] poly) {
		if (poly == null || poly.length < 6) return Double.NaN;
		return Crops.hectares(poly) * total / measured;
	}

	private double regionHa() {
		return haOf(region);
	}

	static String num(double v) {
		String s = String.format(Locale.US, v >= 100 ? "%.0f" : "%.1f", v).replaceAll("\\.0$", "");
		return Tr.lang().equals("en") || Tr.lang().equals("us") ? s : s.replace('.', ',');
	}

	private static String ha(double v) {
		return Double.isNaN(v) ? "\u2014" : num(v) + " ha";
	}

	/** The index of the draft typed over what is left (-1: none). */
	private int tooBig() {
		double sum = 0;
		for (int i = 0; i < draft.size() - 1; i++) {
			Part p = draft.get(i);
			double v = value(p);
			if (Double.isNaN(v)) continue;
			if (v > regionHa() - sum + 0.05) return i;
			sum += v;
		}
		return -1;
	}

	/** The index of the draft that used up the region while parts still wait (-1: none). */
	private int usedUp() {
		double sum = 0;
		for (int i = 0; i < draft.size() - 1; i++) {
			double v = value(draft.get(i));
			if (Double.isNaN(v)) continue;
			sum += v;
			if (sum >= regionHa() - 0.05 && sum <= regionHa() + 0.05) return i;
		}
		return -1;
	}

	private double value(Part p) {
		if (p.hand) return haOf(p.poly);
		return p.typed;
	}

	/** The outlines from the areas typed: slices one after another, the last part takes the rest. */
	private void slices() {
		double[] axis = SplitShape.axis(plane, parcel, lengthwise);
		double all = regionHa(), sum = 0;
		boolean placed = true;
		for (int i = 0; i < draft.size(); i++) {
			Part p = draft.get(i);
			boolean last = i == draft.size() - 1;
			double v = last ? all - sum : value(p);
			if (!last && !Double.isNaN(v) && v > all - sum + 0.05) v = Double.NaN;
			if (p.hand) {
				if (!Double.isNaN(v)) sum += value(p);
				continue;
			}
			if (!placed || Double.isNaN(v) || v <= 0.05 || i == 0 && last) {
				p.poly = null;
				placed = false;
				continue;
			}
			p.poly = SplitShape.slice(plane, region, axis, sum / all, last ? 1 : Math.min(1, (sum + v) / all));
			sum += v;
		}
		geometry = true;
	}

	/** What is wrong with the outlines (points outside the parcel, parts over one another). */
	private String problems() {
		List<double[]> around = plane.flat(parcel);
		List<Part> l = all();
		StringBuilder out = new StringBuilder();
		for (Part p : l) {
			if (p.poly == null) continue;
			List<double[]> q = plane.flat(p.poly);
			StringBuilder pts = new StringBuilder();
			for (int i = 0; i < q.size(); i++) if (SplitShape.outside(around, q.get(i))) pts.append(pts.length() > 0 ? ", " : "").append(i + 1);
			if (pts.length() > 0)
				out.append(Tr.t("Part %1: points %2 go outside the parcel. ", "Partea %1: punctele %2 ies din parcelă. ").replace("%1", "" + p.sub.code).replace("%2", pts));
		}
		for (int i = 0; i < l.size(); i++)
			for (int j = i + 1; j < l.size(); j++)
				if (l.get(i).poly != null && l.get(j).poly != null && SplitShape.overlap(plane.flat(l.get(i).poly), plane.flat(l.get(j).poly)))
					out.append(Tr.t("Part %2 goes over part %1. ", "Partea %2 intră peste partea %1. ").replace("%1", "" + l.get(i).sub.code).replace("%2", "" + l.get(j).sub.code));
		return out.toString().trim();
	}

	private boolean wrong(Part p) {
		if (p.poly == null) return false;
		List<double[]> around = plane.flat(parcel), q = plane.flat(p.poly);
		for (double[] v : q) if (SplitShape.outside(around, v)) return true;
		for (Part o : all()) if (o != p && o.poly != null && SplitShape.overlap(q, plane.flat(o.poly))) return true;
		return false;
	}

	// --- Drawing -----------------------------------------------------------------------------------

	private void draw() {
		int at = page.scroll.getScrollY();
		page.clear();
		controls = summary = messages = null;
		gpsBox = null;
		save = null;
		page.title(Tr.t("Split the parcel", "Împarte parcela"), name + " \u00B7 " + ha(total));
		sketch = new Sketch(act);
		if (view == SETUP) drawSetup();
		else if (view == PART) drawPart();
		else drawParts();
		page.buttons(page.button(Tr.t("Cancel", "Renunță"), false, new Runnable() {
			public void run() {
				host.cancelled();
			}
		}), save = page.button("\u2713 " + Tr.t("Save", "Salvează"), true, new Runnable() {
			public void run() {
				store();
			}
		}));
		update();
		UiKit.restoreY(page.scroll, at);
	}

	private void addSketch() {
		android.util.DisplayMetrics m = act.getResources().getDisplayMetrics();
		int h = Math.min(k.px(230), Math.max(k.px(150), m.heightPixels / 4));
		page.body.addView(Tour.mark(sketch, "s_points"), k.lp(-1, h, 10));
	}

	private TextView chip(String s, boolean on, final Runnable run) {
		TextView t = k.text(s, 15, on ? k.page : k.ink, true);
		t.setGravity(Gravity.CENTER);
		t.setMinHeight(k.px(44));
		t.setMinWidth(k.px(44));
		t.setPadding(k.px(16), k.px(6), k.px(16), k.px(6));
		t.setBackground(k.round(on ? k.ink : Glass.disc(k.dark), k.px(22), 0));
		t.setSelected(on);
		t.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				run.run();
			}
		});
		return t;
	}

	private TextView bar(String left, String right, final Runnable run) {
		LinearLayout r = k.row();
		r.setPadding(k.px(14), k.px(8), k.px(8), k.px(8));
		r.setBackground(k.round(Glass.disc(k.dark), k.px(14), 0));
		r.addView(k.text(left, 15, k.ink, true), k.weight(0));
		TextView t = k.text(right, 15, k.ink, true);
		t.setPadding(k.px(10), k.px(8), k.px(8), k.px(8));
		r.addView(t);
		r.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				run.run();
			}
		});
		summary = r;
		page.body.addView(r, k.lp(-1, -2, 4));
		return t;
	}

	private void drawSetup() {
		bar((lengthwise ? Tr.t("Lengthwise", "Pe lungime") : Tr.t("Widthwise", "Pe lățime")) + " \u00B7 " + Tr.t("%s parts", "%s părți").replace("%s", "" + draft.size()),
				"\u270E " + Tr.t("change", "schimbă"), new Runnable() {
					public void run() {
						typing = false;
						k.hideKeys(page.scrim);
						summary.setVisibility(View.GONE);
						controls.setVisibility(View.VISIBLE);
					}
				});
		controls = k.col();
		controls.addView(k.text(Tr.t("How you split", "Cum împarți"), 13, k.dim, true));
		UiKit.Wrap way = new UiKit.Wrap(act, k.px(8));
		for (int i = 0; i < 2; i++) {
			final boolean l = i == 0;
			way.addView(chip(l ? Tr.t("Lengthwise", "Pe lungime") : Tr.t("Widthwise", "Pe lățime"), lengthwise == l, new Runnable() {
				public void run() {
					lengthwise = l;
					for (Part p : draft) p.hand = false;
					slices();
					draw();
				}
			}));
		}
		controls.addView(way, k.lp(-1, -2, 4));
		controls.addView(k.text(Tr.t("In how many parts", "În câte părți"), 13, k.dim, true), k.lp(-1, -2, 8));
		UiKit.Wrap many = new UiKit.Wrap(act, k.px(8));
		for (int n = 2; n <= 4; n++) {
			final int c = n;
			many.addView(chip("" + n, draft.size() == n, new Runnable() {
				public void run() {
					count(c);
				}
			}));
		}
		many.addView(chip(draft.size() > 4 ? "" + draft.size() : Tr.t("Other number", "Alt număr"), draft.size() > 4, new Runnable() {
			public void run() {
				otherNumber();
			}
		}));
		controls.addView(many, k.lp(-1, -2, 4));
		page.body.addView(controls, k.lp(-1, -2, 2));
		summary.setVisibility(typing ? View.VISIBLE : View.GONE);
		Tour.mark(typing ? summary : controls, "s_how");
		controls.setVisibility(typing ? View.GONE : View.VISIBLE);

		for (int i = 0; i < draft.size(); i++) row(i);
		messages = k.col();
		page.body.addView(messages, k.lp(-1, -2, 4));
		addSketch();
		if (!kept.isEmpty()) {
			UiKit.Wrap w = new UiKit.Wrap(act, k.px(8));
			w.addView(chip(Tr.t("Split the whole parcel", "Împarte toată parcela"), false, new Runnable() {
				public void run() {
					splitAll();
				}
			}));
			page.body.addView(w, k.lp(-1, -2, 8));
		}
		// The division done: the crop now and the next one for each part.
		boolean done = true;
		for (Part p : draft) done &= p.poly != null;
		if (done) for (Part p : draft) page.body.addView(card(p, false), k.lp(-1, -2, 8));
	}

	private void row(int i) {
		final Part p = draft.get(i);
		boolean last = i == draft.size() - 1;
		LinearLayout r = k.row();
		p.label = k.text(Tr.t("Part %s", "Partea %s").replace("%s", "" + p.sub.code), 16, k.ink, true);
		r.addView(p.label, new LinearLayout.LayoutParams(k.px(92), -2));
		if (last) {
			p.field = null;
			p.rest = k.text("", 16, k.ink, true);
			r.addView(p.rest);
			TextView note = k.text(Tr.t("the rest, worked out", "restul, calculat"), 13, k.dim, false);
			note.setPadding(k.px(10), 0, 0, 0);
			r.addView(note, k.weight(0));
			r.setMinimumHeight(k.px(40));
		} else {
			final EditText e = new EditText(act);
			e.setSingleLine(true);
			e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
			e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
			e.setHint("ha");
			e.setContentDescription(Tr.t("Part %s, hectares", "Partea %s, hectare").replace("%s", "" + p.sub.code));
			double v = value(p);
			e.setText(Double.isNaN(v) ? "" : num(v));
			style(e, 16);
			e.setOnFocusChangeListener(new View.OnFocusChangeListener() {
				public void onFocusChange(View x, boolean has) {
					if (!has || controls == null) return;
					typing = true;
					controls.setVisibility(View.GONE);
					summary.setVisibility(View.VISIBLE);
				}
			});
			e.addTextChangedListener(new TextWatcher() {
				public void beforeTextChanged(CharSequence s, int a, int b, int c) {
				}

				public void onTextChanged(CharSequence s, int a, int b, int c) {
				}

				public void afterTextChanged(Editable s) {
					double n = UiKit.num(e);
					p.typed = !Double.isNaN(n) && n > 0 ? n : Double.NaN;
					p.hand = false;
					boolean was = complete();
					slices();
					// the crop cards come or go with the division
					if (was != complete()) redrawKeeping(p);
					else update();
				}
			});
			p.field = e;
			// large text on a narrow phone: a shorter field, so that "points" stays whole
			android.content.res.Configuration cf = act.getResources().getConfiguration();
			r.addView(e, new LinearLayout.LayoutParams(k.px((TextSize.get(act) > 1.15f || cf.fontScale > 1.15f) && cf.screenWidthDp < 400 ? 68 : 104), -2));
			p.unit = k.text("ha", 16, k.ink, true);
			p.unit.setPadding(k.px(10), 0, 0, 0);
			r.addView(p.unit);
			r.addView(new View(act), new LinearLayout.LayoutParams(0, 1, 1));
			p.dots = chip("\u2316 " + Tr.t("points", "puncte"), false, new Runnable() {
				public void run() {
					openPart(p, true);
				}
			});
			// longer words in another language: when the row is too narrow, "points" goes on its own line
			int free = View.MeasureSpec.UNSPECIFIED;
			r.measure(free, free);
			p.dots.measure(free, free);
			if (r.getMeasuredWidth() + p.dots.getMeasuredWidth() > act.getResources().getDisplayMetrics().widthPixels - k.px(32)) {
				page.body.addView(r, k.lp(-1, -2, 8));
				r = new LinearLayout(act);
				r.setGravity(Gravity.RIGHT);
			}
			r.addView(p.dots, new LinearLayout.LayoutParams(-2, -2));
		}
		page.body.addView(r, k.lp(-1, -2, 8));
	}

	private boolean complete() {
		for (Part p : draft) if (p.poly == null) return false;
		return true;
	}

	/** Draws the window again while the farmer types in the field of P. */
	private void redrawKeeping(final Part p) {
		final int at = p.field == null ? 0 : p.field.getSelectionStart();
		final String text = p.field == null ? "" : p.field.getText().toString();
		draw();
		if (p.field == null) return;
		p.field.requestFocus();
		p.field.setSelection(Math.min(at, p.field.getText().length()));
		if (!p.field.getText().toString().equals(text)) {
			p.field.setText(text);
			p.field.setSelection(Math.min(at, text.length()));
		}
	}

	private void style(EditText e, float sp) {
		e.setTextColor(k.ink);
		e.setHintTextColor(k.dim);
		e.setTypeface(Fonts.bold(act));
		TextSize.size(e, sp, k.ts);
		e.setPadding(k.px(12), k.px(9), k.px(8), k.px(9));
		e.setBackground(k.round(k.card, k.px(12), k.edge));
	}

	private void count(int n) {
		List<Part> old = new ArrayList<Part>(draft);
		draft.clear();
		for (int i = 0; i < n; i++) draft.add(i < old.size() ? old.get(i) : newPart());
		for (Part p : draft) p.hand = false;
		slices();
		draw();
	}

	private void otherNumber() {
		sheet = k.new Sheet(page.scrim, "pencil", Tr.t("In how many parts", "În câte părți"));
		sheet.compact = true;
		LinearLayout c = k.col();
		final int max = Crops.MAX_PARTS - kept.size();
		final EditText n = k.field(c, Tr.t("Number of parts (2 to %s)", "Numărul de părți (2 - %s)").replace("%s", "" + max), "", "5", true);
		sheet.buttons(c, Tr.t("Done", "Gata"), new Runnable() {
			public void run() {
				double v = UiKit.num(n);
				if (Double.isNaN(v) || v != Math.floor(v) || v < 2 || v > max) {
					n.setError(Tr.t("Number of parts (2 to %s)", "Numărul de părți (2 - %s)").replace("%s", "" + max));
					return;
				}
				sheet.close();
				count((int) v);
			}
		});
				Tour.mark((View) n.getTag(), "sp_n");
		sheet.tour(WinTours.splitParts());
		sheet.show(c);
	}

	private void note(String s, int kind) {
		int bg = kind == 2 ? k.dark ? 0xFF5C1D18 : 0xFFFFE2E0 : kind == 1 ? k.dark ? 0xFF4A3200 : 0xFFFFF0D2 : k.dark ? 0xFF17301F : 0xFFE9F0E6;
		TextView t = k.text(s, 14.5f, k.ink, false);
		t.setPadding(k.px(14), k.px(9), k.px(14), k.px(9));
		t.setBackground(k.round(bg, k.px(12), kind == 2 ? 0xFFC0392B : kind == 1 ? 0xFFC9930F : 0));
		messages.addView(t, k.lp(-1, -2, 4));
	}

	private String names(int from) {
		StringBuilder b = new StringBuilder();
		for (int i = from; i < draft.size(); i++) {
			if (i > from) b.append(i == draft.size() - 1 ? Tr.t(" and ", " și ") : ", ");
			b.append(draft.get(i).sub.code);
		}
		return b.toString();
	}

	/** Messages, the rest, the sketch and Save after a change (the fields stay). */
	private void update() {
		if (messages != null) messages.removeAllViews();
		boolean stop = false;
		String bad = problems();
		if (view == SETUP) {
			final int over = tooBig(), used = over < 0 ? usedUp() : -1;
			double sum = 0, max = 0;
			int filled = 0;
			while (filled < draft.size() - 1 && !Double.isNaN(value(draft.get(filled)))) {
				sum += value(draft.get(filled));
				max = Math.max(max, value(draft.get(filled)));
				filled++;
			}
			Part last = draft.get(draft.size() - 1);
			double rest = regionHa() - sum;
			last.rest.setText(filled == draft.size() - 1 && over < 0 && rest > 0.05 ? ha(rest) : "\u2014");
			for (int i = 0; i < draft.size(); i++) {
				Part p = draft.get(i);
				boolean off = used >= 0 && i > used;
				p.label.setAlpha(off ? 0.4f : 1);
				if (p.field != null) {
					p.field.setEnabled(!off);
					p.field.setAlpha(off ? 0.4f : 1);
					p.unit.setAlpha(off ? 0.4f : 1);
					p.dots.setEnabled(!off);
					p.dots.setAlpha(off ? 0.4f : 1);
					p.field.setBackground(k.round(k.card, k.px(12), i == over ? 0xFFC0392B : k.edge));
				}
			}
			if (!freed.isEmpty()) note(freed, 0);
			if (over >= 0) {
				double before = 0;
				for (int i = 0; i < over; i++) if (!Double.isNaN(value(draft.get(i)))) before += value(draft.get(i));
				note(Tr.t("Part %1 can have at most %2.", "Partea %1 poate avea cel mult %2.").replace("%1", "" + draft.get(over).sub.code).replace("%2", ha(regionHa() - before)), 2);
				stop = true;
			} else if (used >= 0) {
				note(Tr.t("The area is used up. You cannot define part %s any more.", "Suprafața s-a terminat. Nu mai poți defini partea %s.").replace("%s", "" + draft.get(used + 1).sub.code), 2);
				UiKit.Wrap w = new UiKit.Wrap(act, k.px(8));
				if (used >= 1) w.addView(chip(Tr.t("Split in %s", "Împarte în %s").replace("%s", "" + (used + 1)), false, new Runnable() {
					public void run() {
						typing = false;
						k.hideKeys(page.scrim);
						count(used + 1);
					}
				}));
				w.addView(chip(Tr.t("Make %s smaller", "Micșorează %s").replace("%s", "" + draft.get(used).sub.code), false, new Runnable() {
					public void run() {
						EditText e = draft.get(used).field;
						if (e == null) return;
						e.requestFocus();
						e.selectAll();
					}
				}));
				messages.addView(w, k.lp(-1, -2, 8));
				stop = true;
			} else if (filled > 0 && filled < draft.size() - 1) {
				int left = draft.size() - filled;
				if (rest / left < 0.25 * sum / filled)
					note("\u26A0 " + Tr.t("Only %1 left for %2. You can go on.", "A rămas doar %1 pentru %2. Poți continua.").replace("%1", ha(rest)).replace("%2", names(filled)), 1);
				else note(Tr.t("%1 left for %2.", "Au rămas %1 pentru %2.").replace("%1", ha(rest)).replace("%2", names(filled)), 0);
			} else if (filled == draft.size() - 1) {
				if (rest < 0.25 * sum / filled)
					note("\u26A0 " + Tr.t("Only %1 left for %2. You can go on.", "A rămas doar %1 pentru %2. Poți continua.").replace("%1", ha(rest)).replace("%2", names(filled)), 1);
				else if (rest > 2 * max)
					note("\u26A0 " + Tr.t("Part %1 will have %2, much more than the others.", "Partea %1 va avea %2, mult mai mult decât celelalte.").replace("%1", "" + last.sub.code).replace("%2", ha(rest)), 1);
				else if (bad.isEmpty()) note(Tr.t("Tap a part to move its points or type the coordinates.", "Atinge o parte ca să-i muți punctele sau să scrii coordonatele."), 0);
			}
			if (!bad.isEmpty()) note(bad, 2);
			stop |= !bad.isEmpty() || !complete();
		} else {
			if (view == PART && !moved.isEmpty()) note(moved, 1);
			if (!bad.isEmpty()) note(bad, 2);
			stop = !bad.isEmpty();
			if (view == PART) stop |= open.poly != null && open.poly.length < 6;
		}
		// the crop cards follow the areas typed
		for (Part p : all()) if (p.title != null) p.title.setText(title(p));
		if (save != null) {
			save.setEnabled(!stop);
			save.setAlpha(stop ? 0.4f : 1);
		}
		sketch.invalidate();
	}

	// --- One part: its points (mockup 3b) ---------------------------------------------------------

	private static final class Link {
		Part part;
		int at;

		Link(Part part, int at) {
			this.part = part;
			this.at = at;
		}
	}

	private List<Link> links(Part of, int i) {
		List<Link> out = new ArrayList<Link>();
		double x = plane.x(of.poly[2 * i + 1]), y = plane.y(of.poly[2 * i]);
		for (Part p : all()) {
			if (p == of || p.poly == null) continue;
			for (int j = 0; 2 * j + 1 < p.poly.length; j++)
				if (Math.hypot(plane.x(p.poly[2 * j + 1]) - x, plane.y(p.poly[2 * j]) - y) < 0.8) out.add(new Link(p, j));
		}
		return out;
	}

	/** Point I of the open part goes to LA, LO, with the points that stood on it. */
	private void move(int i, double la, double lo, List<Link> with) {
		open.poly[2 * i] = la;
		open.poly[2 * i + 1] = lo;
		open.hand = true;
		StringBuilder others = new StringBuilder();
		for (Link l : with) {
			l.part.poly[2 * l.at] = la;
			l.part.poly[2 * l.at + 1] = lo;
			l.part.hand = true;
			others.append(Tr.t(" %1, the neighbour, takes the difference: %2.", " %1, vecina, ia diferența: %2.").replace("%1", "" + l.part.sub.code).replace("%2", ha(haOf(l.part.poly))));
		}
		moved = others.length() == 0 ? "" : open.sub.code + ": " + ha(haOf(open.poly)) + "." + others;
		geometry = true;
	}

	private void openPart(Part p, boolean fields) {
		backTo = view;
		open = p;
		view = PART;
		showFields = fields;
		pick = -1;
		moved = "";
		typing = false;
		k.hideKeys(page.scrim);
		page.scroll.scrollTo(0, 0);
		draw();
	}

	private void leavePart() {
		k.hideKeys(page.scrim);
		if (open.poly != null && open.poly.length < 6) open.poly = null;
		if (open.hand && draft.contains(open)) open.typed = Double.NaN;
		open = null;
		pick = -1;
		view = backTo;
		draw();
	}

	private int points(Part p) {
		return p.poly == null ? 0 : p.poly.length / 2;
	}

	private void drawPart() {
		final Part p = open;
		bar(Tr.t("Part %s", "Partea %s").replace("%s", "" + p.sub.code) + " \u00B7 " + ha(haOf(p.poly)), "\u2039 " + Tr.t("all parts", "toate părțile"), new Runnable() {
			public void run() {
				leavePart();
			}
		});
		messages = k.col();
		page.body.addView(messages, k.lp(-1, -2, 4));
		if (showFields) fields(p);
		addSketch();
		UiKit.Wrap w = new UiKit.Wrap(act, k.px(8));
		w.addView(chip("\u2316 " + Tr.t("Coordinates", "Coordonate"), showFields, new Runnable() {
			public void run() {
				showFields = !showFields;
				k.hideKeys(page.scrim);
				draw();
			}
		}));
		w.addView(chip("+ " + Tr.t("Point", "Punct"), false, new Runnable() {
			public void run() {
				addPoint();
			}
		}));
		if (pick >= 0 && points(p) > 3) w.addView(chip("\uD83D\uDDD1 " + Tr.t("Delete point %s", "Șterge punctul %s").replace("%s", "" + (pick + 1)), false, new Runnable() {
			public void run() {
				removePoint(pick);
			}
		}));
		if (all().size() > 1) w.addView(chip(Tr.t("Take the shared points", "Ia punctele comune"), false, new Runnable() {
			public void run() {
				shared();
			}
		}));
		if (!gpsWanted) w.addView(chip("\u2316 " + Tr.t("Point here", "Punct aici"), false, new Runnable() {
			public void run() {
				gpsWanted = true;
				if (!ro.meteoalarm.android.Locator.allowed(act)) act.gpsOnMap();
				gpsStart();
				draw();
			}
		}));
		page.body.addView(w, k.lp(-1, -2, 8));
		if (gpsWanted) {
			gpsBox = k.col();
			page.body.addView(gpsBox, k.lp(-1, -2, 4));
			gpsFill();
		}
		if (!showFields) {
			View avg = CoordsPage.average(k, p.poly == null ? new double[0] : p.poly, st0.gps);
			if (avg != null && !gpsWanted) page.body.addView(avg, k.lp(-1, -2, 8));
		}
	}

	/** The points typed: in the system chosen in the Coordinates window. */
	private void fields(final Part p) {
		CoordsPage.What what = new CoordsPage.What();
		what.points = parcel;
		what.country = Nav.country(act, null, parcel[0], parcel[1]);
		final CoordsPage fmt = new CoordsPage(act, k, 0, what, null);
		for (int i = 0; i < points(p); i++) {
			final int at = i;
			final List<Link> with = links(p, i);
			LinearLayout r = k.row();
			r.addView(k.text("" + (i + 1), 15, k.ink, true), new LinearLayout.LayoutParams(k.px(22), -2));
			String[] f = fmt.fields(p.poly[2 * i], p.poly[2 * i + 1]), h = fmt.heads();
			final EditText a = field(f[0], (i + 1) + ". " + h[0], fmt.degrees()), b = field(f[1], (i + 1) + ". " + h[1], fmt.degrees());
			TextWatcher tw = new TextWatcher() {
				public void beforeTextChanged(CharSequence s, int x, int y, int z) {
				}

				public void onTextChanged(CharSequence s, int x, int y, int z) {
				}

				public void afterTextChanged(Editable s) {
					double[] q = fmt.point(a.getText().toString(), b.getText().toString());
					// a half-typed number does not send the point across the world
					if (q == null || fmt.metresOff(q) > 5000) return;
					move(at, q[0], q[1], with);
					update();
				}
			};
			a.addTextChangedListener(tw);
			b.addTextChangedListener(tw);
			r.addView(a, k.weight(2));
			r.addView(b, k.weight(6));
			Double e = st0.gps.get(Crops.gpsKey(p.poly[2 * i], p.poly[2 * i + 1]));
			if (e != null) {
				TextView t = k.text("\uD83D\uDCCD\u00B1" + CoordsPage.metres(e), 13, 0xFF2F6FE4, true);
				t.setPadding(k.px(6), 0, 0, 0);
				r.addView(t);
			}
			page.body.addView(r, k.lp(-1, -2, 6));
		}
		if (points(p) == 0) page.body.addView(TextSize.fixed(k.text(Tr.t("Press + Point for each point of the part, or take the shared points.", "Apasă + Punct pentru fiecare punct al părții sau ia punctele comune."), 14, k.dim, false), 13), k.lp(-1, -2, 6));
		View avg = CoordsPage.average(k, p.poly == null ? new double[0] : p.poly, st0.gps);
		if (avg != null) page.body.addView(avg, k.lp(-1, -2, 8));
	}

	private EditText field(String text, String say, boolean words) {
		EditText e = new EditText(act);
		e.setSingleLine(true);
		e.setInputType(words ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
				: InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
		e.setText(text);
		e.setContentDescription(say);
		style(e, words ? 13 : 15);
		return e;
	}

	/** A new point in the middle of the longest side (or one of the first three). */
	private void addPoint() {
		Part p = open;
		int n = points(p);
		if (n >= MAX_POINTS) {
			act.toast(Tr.t("At most %s points.", "Cel mult %s puncte.").replace("%s", "" + MAX_POINTS));
			return;
		}
		double la, lo;
		int after = n - 1;
		if (n < 3) {
			double[] mid = Crops.centre(region != null && draft.contains(p) ? region : parcel);
			la = mid[0] + (n == 1 ? 0 : n == 2 ? -0.0003 : 0.0003);
			lo = mid[1] + (n == 1 ? 0.0004 : n == 0 ? -0.0004 : 0);
		} else {
			double best = -1;
			for (int i = 0; i < n; i++) {
				int j = (i + 1) % n;
				double d = Math.hypot(plane.x(p.poly[2 * j + 1]) - plane.x(p.poly[2 * i + 1]), plane.y(p.poly[2 * j]) - plane.y(p.poly[2 * i]));
				if (d > best) {
					best = d;
					after = i;
				}
			}
			int j = (after + 1) % n;
			la = (p.poly[2 * after] + p.poly[2 * j]) / 2;
			lo = (p.poly[2 * after + 1] + p.poly[2 * j + 1]) / 2;
		}
		insert(after + 1, la, lo);
		draw();
	}

	private void insert(int at, double la, double lo) {
		Part p = open;
		int n = points(p);
		double[] c = new double[2 * n + 2];
		if (n > 0) {
			System.arraycopy(p.poly, 0, c, 0, 2 * at);
			System.arraycopy(p.poly, 2 * at, c, 2 * at + 2, 2 * n - 2 * at);
		}
		c[2 * at] = la;
		c[2 * at + 1] = lo;
		p.poly = c;
		p.hand = true;
		geometry = true;
	}

	private void removePoint(int i) {
		Part p = open;
		if (points(p) <= 3) return;
		double[] c = new double[p.poly.length - 2];
		System.arraycopy(p.poly, 0, c, 0, 2 * i);
		System.arraycopy(p.poly, 2 * i + 2, c, 2 * i, c.length - 2 * i);
		p.poly = c;
		p.hand = true;
		geometry = true;
		pick = -1;
		draw();
	}

	/** The two points of the neighbour that face this part become its own. */
	private void shared() {
		Part p = open, near = null;
		List<Part> l = all();
		double[] axis = SplitShape.axis(plane, parcel, lengthwise);
		double best = Double.MAX_VALUE;
		int me = l.indexOf(p);
		for (int i = 0; i < l.size(); i++) {
			Part o = l.get(i);
			if (o == p || o.poly == null) continue;
			double d = p.poly == null ? Math.abs(i - me) + (i > me ? 0.5 : 0) : apart(Crops.centre(o.poly), Crops.centre(p.poly));
			if (d < best) {
				best = d;
				near = o;
			}
		}
		if (near == null) return;
		double[] c = Crops.centre(near.poly), to = p.poly != null && points(p) >= 3 ? Crops.centre(p.poly) : null;
		double dx = to == null ? axis[0] * (l.indexOf(near) < me ? 1 : -1) : plane.x(to[1]) - plane.x(c[1]);
		double dy = to == null ? axis[1] * (l.indexOf(near) < me ? 1 : -1) : plane.y(to[0]) - plane.y(c[0]);
		int first = -1, second = -1;
		double a = -Double.MAX_VALUE, b = a;
		for (int i = 0; i < near.poly.length / 2; i++) {
			double s = (plane.x(near.poly[2 * i + 1]) - plane.x(c[1])) * dx + (plane.y(near.poly[2 * i]) - plane.y(c[0])) * dy;
			if (s > a) {
				b = a;
				second = first;
				a = s;
				first = i;
			} else if (s > b) {
				b = s;
				second = i;
			}
		}
		if (second < 0) return;
		double[][] two = { { near.poly[2 * first], near.poly[2 * first + 1] }, { near.poly[2 * second], near.poly[2 * second + 1] } };
		if (points(p) < 3) {
			for (double[] q : two) insert(points(p), q[0], q[1]);
		} else {
			int used = -1;
			for (double[] q : two) {
				int at = -1;
				double d = Double.MAX_VALUE;
				for (int i = 0; i < points(p); i++) {
					if (i == used) continue;
					double e = apart(new double[] { p.poly[2 * i], p.poly[2 * i + 1] }, q);
					if (e < d) {
						d = e;
						at = i;
					}
				}
				used = at;
				p.poly[2 * at] = q[0];
				p.poly[2 * at + 1] = q[1];
			}
			p.hand = true;
			geometry = true;
		}
		Log3.i(act, "ÎMPARTE", name + ": punctele comune cu " + near.sub.code);
		draw();
	}

	private double apart(double[] a, double[] b) {
		return Math.hypot(plane.x(a[1]) - plane.x(b[1]), plane.y(a[0]) - plane.y(b[0]));
	}

	// --- "Point here" (mockup 6) ------------------------------------------------------------------

	void gpsStart() {
		if (!gpsWanted || gpsListener != null || !ro.meteoalarm.android.Locator.allowed(act)) return;
		LocationManager lm = (LocationManager) act.getSystemService(Context.LOCATION_SERVICE);
		if (lm == null || !lm.getAllProviders().contains(LocationManager.GPS_PROVIDER)) return;
		gpsListener = new LocationListener() {
			public void onLocationChanged(Location l) {
				if (page.scrim.getParent() == null) {
					gpsStop();
					return;
				}
				fixLat = l.getLatitude();
				fixLon = l.getLongitude();
				fixAcc = l.hasAccuracy() ? l.getAccuracy() : 99;
				fixAt = android.os.SystemClock.elapsedRealtime();
				gpsFill();
				sketch.invalidate();
			}

			public void onStatusChanged(String p, int status, android.os.Bundle extras) {
			}

			public void onProviderEnabled(String p) {
			}

			public void onProviderDisabled(String p) {
				fixLat = Double.NaN;
				gpsFill();
			}
		};
		try {
			lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, gpsListener, android.os.Looper.getMainLooper());
		} catch (Exception e) {
			gpsListener = null;
			Log.e(act, "ÎMPARTE", "GPS", e);
		}
	}

	void gpsStop() {
		if (gpsListener == null) return;
		LocationManager lm = (LocationManager) act.getSystemService(Context.LOCATION_SERVICE);
		if (lm != null) lm.removeUpdates(gpsListener);
		gpsListener = null;
		fixLat = Double.NaN;
	}

	private boolean fresh() {
		return !Double.isNaN(fixLat) && android.os.SystemClock.elapsedRealtime() - fixAt < 10000;
	}

	private void gpsFill() {
		if (gpsBox == null || view != PART) return;
		gpsBox.removeAllViews();
		boolean has = fresh();
		String say = !ro.meteoalarm.android.Locator.allowed(act) ? Tr.t("Allow the location to use \u201CPoint here\u201D.", "Permite localizarea ca să folosești „Punct aici”.")
				: !has ? Tr.t("Waiting for the GPS\u2026 Keep the location on, under open sky.", "Aștept GPS-ul… Ține localizarea pornită, sub cer liber.")
				: fixAcc > 20 ? "\u26A0 " + Tr.t("Weak precision: \u00B1%s m. Stay still a moment, under open sky.", "Precizie slabă: ±%s m. Stai puțin pe loc, sub cer liber.").replace("%s", CoordsPage.metres(fixAcc))
				: "\uD83D\uDCCD " + Tr.t("GPS precision: \u00B1%s m. Choose a point of the part.", "Precizie GPS: ±%s m. Alege un punct al părții.").replace("%s", CoordsPage.metres(fixAcc));
		TextView t = k.text(say, 14.5f, k.ink, true);
		t.setPadding(k.px(12), k.px(9), k.px(12), k.px(9));
		t.setBackground(k.round(has && fixAcc > 20 ? k.dark ? 0xFF4A3200 : 0xFFFFE7C2 : k.dark ? 0xFF17301F : 0xFFE9F0E6, k.px(12), 0));
		gpsBox.addView(t);
		UiKit.Wrap w = new UiKit.Wrap(act, k.px(8));
		if (pick >= 0) w.addView(here(Tr.t("Point here (point %s)", "Punct aici (punctul %s)").replace("%s", "" + (pick + 1)), has, pick));
		w.addView(here(Tr.t("Point here (new)", "Punct aici (nou)"), has, -1));
		gpsBox.addView(w, k.lp(-1, -2, 8));
		View avg = CoordsPage.average(k, open.poly == null ? new double[0] : open.poly, st0.gps);
		if (avg != null && !showFields) gpsBox.addView(avg, k.lp(-1, -2, 8));
	}

	private TextView here(String s, boolean on, final int at) {
		TextView t = chip("\u2316 " + s, false, new Runnable() {
			public void run() {
				pointHere(at);
			}
		});
		t.setTextColor(k.onAcc);
		t.setBackground(k.round(k.accent, k.px(22), 0));
		t.setEnabled(on);
		t.setAlpha(on ? 1 : 0.45f);
		return t;
	}

	private void pointHere(int at) {
		if (!fresh()) return;
		double la = fixLat, lo = fixLon;
		// a point just outside the parcel, within the GPS error, is put on its edge
		List<double[]> around = plane.flat(parcel);
		double x = plane.x(lo), y = plane.y(la);
		if (!SplitShape.inside(around, x, y) && SplitShape.toEdge(around, x, y) <= fixAcc) {
			double[] on = Crops.onEdge(parcel, la, lo);
			la = on[0];
			lo = on[1];
		}
		st0.gps.put(Crops.gpsKey(la, lo), (double) fixAcc);
		int n = points(open);
		if (at >= 0 && at < n) move(at, la, lo, links(open, at));
		else {
			if (n >= MAX_POINTS) {
				act.toast(Tr.t("At most %s points.", "Cel mult %s puncte.").replace("%s", "" + MAX_POINTS));
				return;
			}
			int after = n - 1;
			if (n >= 3) {
				double best = Double.MAX_VALUE;
				List<double[]> q = plane.flat(open.poly);
				for (int i = 0; i < n; i++) {
					double d = SplitShape.toSegment(q.get(i), q.get((i + 1) % n), plane.x(lo), plane.y(la));
					if (d < best) {
						best = d;
						after = i;
					}
				}
			}
			insert(after + 1, la, lo);
		}
		pick = -1;
		Log3.i(act, "ÎMPARTE", name + " " + open.sub.code + ": punct aici ±" + Math.round(fixAcc) + " m");
		draw();
	}

	// --- The parts: crops, delete, split again (mockup 5) -----------------------------------------

	private void drawParts() {
		for (Part p : kept) page.body.addView(card(p, true), k.lp(-1, -2, 8));
		messages = k.col();
		page.body.addView(messages, k.lp(-1, -2, 4));
		if (kept.size() == 1)
			page.body.addView(k.text(Tr.t("One part is left: on Save it takes the whole parcel.", "A rămas o singură parte: la salvare ea ia toată parcela."), 14, k.dim, false), k.lp(-1, -2, 4));
		addSketch();
		UiKit.Wrap w = new UiKit.Wrap(act, k.px(8));
		w.addView(chip(Tr.t("Split again", "Împarte din nou"), false, new Runnable() {
			public void run() {
				splitAll();
			}
		}));
		page.body.addView(w, k.lp(-1, -2, 8));
	}

	/** The whole parcel split again; the crops pass to the new parts in order. */
	private void splitAll() {
		List<Part> old = all();
		if (view == PARTS) before = new ArrayList<Part>(kept);
		int n = Math.max(2, Math.min(Crops.MAX_PARTS, old.size()));
		kept.clear();
		draft.clear();
		freed = "";
		setup(parcel.clone(), n);
		for (int i = 0; i < Math.min(old.size(), draft.size()); i++) draft.get(i).sub = old.get(i).sub.copy();
		draw();
	}

	private View card(final Part p, boolean delete) {
		LinearLayout c = k.col();
		c.setPadding(k.px(14), k.px(8), k.px(10), k.px(10));
		c.setBackground(k.round(Glass.disc(k.dark), k.px(16), 0));
		LinearLayout head = k.row();
		p.title = k.text(title(p), 17, k.ink, true);
		head.addView(p.title, k.weight(0));
		if (delete) {
			TextView x = k.text("\uD83D\uDDD1 " + Tr.t("delete", "șterge"), 14, k.ink, false);
			x.setPadding(k.px(10), k.px(10), k.px(4), k.px(10));
			x.setContentDescription(Tr.t("Delete part %s", "Șterge partea %s").replace("%s", "" + p.sub.code));
			x.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					askDelete(p);
				}
			});
			head.addView(x);
		}
		c.addView(head);
		Tour.mark(c, "s_crop");
		c.addView(crop(p, false), k.lp(-1, -2, 4));
		c.addView(crop(p, true), k.lp(-1, -2, 6));
		return c;
	}

	private String title(Part p) {
		return Tr.t("Part %s", "Partea %s").replace("%s", "" + p.sub.code) + " \u00B7 " + ha(haOf(p.poly));
	}

	private View crop(final Part p, final boolean next) {
		LinearLayout r = k.row();
		TextView when = k.text(next ? Tr.t("Next", "Urmează") : Tr.t("Now", "Acum"), 14.5f, k.ink, false);
		// large text: the word stays whole, the chip takes what is left
		when.setSingleLine(true);
		when.setMinWidth(k.px(86));
		when.setPadding(0, 0, k.px(8), 0);
		r.addView(when, new LinearLayout.LayoutParams(-2, -2));
		String key = next ? p.sub.next : p.sub.crop;
		int type = next ? p.sub.nextType : p.sub.ctype;
		Agro.Crop c = key.length() == 0 ? null : Agro.crop(key) != null ? Agro.crop(key) : Agro.own(key, type);
		TextView t = chip(c == null ? Tr.t("Choose the crop", "Alege cultura") : "\u25A0 " + c.name(), false, new Runnable() {
			public void run() {
				pickCrop(p, next);
			}
		});
		if (c != null) {
			android.text.SpannableString s = new android.text.SpannableString("\u25A0 " + c.name());
			s.setSpan(new android.text.style.ForegroundColorSpan(Crops.color(c.type < 0 || c.type > 4 ? 5 : c.type, 0)), 0, 1, 0);
			t.setText(s);
		}
		t.setBackground(k.round(k.card, k.px(22), 0));
		r.addView(t);
		return r;
	}

	private void pickCrop(final Part p, final boolean next) {
		k.hideKeys(page.scrim);
		sheet = k.new Sheet(page.scrim, "note", (next ? Tr.t("Next", "Urmează") : Tr.t("Now", "Acum")) + " \u00B7 " + Tr.t("Part %s", "Partea %s").replace("%s", "" + p.sub.code));
		sheet.compact = true;
		LinearLayout c = k.col();
		UiKit.Wrap w = new UiKit.Wrap(act, k.px(8));
		final String now = next ? p.sub.next : p.sub.crop;
		for (final Agro.Crop crop : Agro.CROPS)
			if (!crop.noGdd() || Demo3.on(act)) w.addView(chip((now.equals(crop.key) ? "\u2713 " : "") + crop.name(), false, new Runnable() {
				public void run() {
					choose(p, next, crop.key, crop.type);
				}
			}));
		if (next && now.length() > 0) w.addView(chip(Tr.t("None", "Niciuna"), false, new Runnable() {
			public void run() {
				choose(p, true, "", -1);
			}
		}));
		c.addView(Tour.mark(w, "pn_crop"), k.lp(-1, -2, 4));
		sheet.tour(WinTours.splitCrop());
		sheet.show(c);
	}

	private void choose(Part p, boolean next, String key, int type) {
		if (next) {
			p.sub.next = key;
			p.sub.nextType = type;
		} else if (!p.sub.crop.equals(key)) {
			p.sub.crop = key;
			p.sub.ctype = type;
			p.sub.mat = 1;
			p.sub.sow = "";
			p.sub.variety = "";
		}
		sheet.close();
		Log3.i(act, "ÎMPARTE", name + " " + p.sub.code + (next ? ": urmează " : ": acum ") + key);
		draw();
	}

	private void askDelete(final Part p) {
		final Runnable go = new Runnable() {
			public void run() {
				kept.remove(p);
				geometry = true;
				double[] gone = p.poly;
				freed = Tr.t("Part %1 deleted. %2 are free. Split them again.", "Partea %1 ștearsă. Sunt %2 libere. Împarte din nou.").replace("%1", "" + p.sub.code).replace("%2", ha(haOf(gone)));
				Log3.i(act, "ÎMPARTE", name + ": partea " + p.sub.code + " ștearsă");
				if (kept.isEmpty()) {
					freed = "";
					setup(parcel.clone(), 2);
				} else setup(gone, 2);
				draw();
			}
		};
		if (p.sub.crop.length() == 0 && p.sub.next.length() == 0 && p.sub.sow.length() == 0) {
			go.run();
			return;
		}
		Ask.show(act, k.dark, Tr.t("Delete part %s?", "Ștergi partea %s?").replace("%s", "" + p.sub.code),
				Tr.t("It has a crop. Its history stays with the whole parcel. Its %s go back to the rest.", "Are cultură. Istoricul ei rămâne la parcela mare. Suprafața de %s se întoarce la rest.").replace("%s", ha(haOf(p.poly))),
				null, Tr.t("Delete", "Șterge"), Tr.t("Cancel", "Renunță"), false, -1, true, new Ask.Pick() {
					public void pick(int b) {
						if (b == 1) go.run();
					}
				});
	}

	// --- Save --------------------------------------------------------------------------------------

	private void store() {
		Crops.State st = st0.copy();
		List<Part> l = all();
		if (view == PART && draft.contains(open)) for (Part p : draft) if (p.poly == null) return;
		for (Part p : l) if (p.poly == null || p.poly.length < 6) return;
		java.util.Collections.sort(l, new java.util.Comparator<Part>() {
			public int compare(Part a, Part b) {
				return a.sub.code - b.sub.code;
			}
		});
		st.subs.clear();
		for (Part p : l) st.subs.add(p.sub);
		if (geometry) {
			st.cuts.clear();
			st.polys.clear();
			if (l.size() > 1) {
				for (Part p : l) st.polys.add(p.poly.clone());
				Crops.shareOut(st, parcel);
			} else {
				st.subs.get(0).code = 'A';
				st.subs.get(0).pct = Double.NaN;
			}
		}
		k.hideKeys(page.scrim);
		Log3.i(act, "ÎMPARTE", name + ": salvat · " + l.size() + " părți");
		host.saved(st);
	}

	// --- The sketch --------------------------------------------------------------------------------

	private final class Sketch extends View {
		private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
		private double scale = 1, cx, cy;
		private int drag = -1;
		private List<Link> with;
		private float downX, downY;
		private boolean dragged;

		Sketch(Context c) {
			super(c);
			setBackground(k.round(k.dark ? 0xFF1F231D : 0xFFEEF0E6, k.px(16), 0));
			paint.setTypeface(Fonts.bold(c));
			setContentDescription(Tr.t("Sketch of the parcel with its parts", "Schița parcelei cu părțile ei"));
		}

		private void fit() {
			List<double[]> q = plane.flat(parcel);
			for (Part p : all()) if (p.poly != null) q.addAll(plane.flat(p.poly));
			double x0 = Double.MAX_VALUE, x1 = -x0, y0 = x0, y1 = -x0;
			for (double[] v : q) {
				x0 = Math.min(x0, v[0]);
				x1 = Math.max(x1, v[0]);
				y0 = Math.min(y0, v[1]);
				y1 = Math.max(y1, v[1]);
			}
			float m = k.px(18);
			scale = Math.min((getWidth() - 2 * m) / Math.max(1, x1 - x0), (getHeight() - 2 * m) / Math.max(1, y1 - y0));
			cx = (x0 + x1) / 2;
			cy = (y0 + y1) / 2;
		}

		private float sx(double lo) {
			return (float) (getWidth() / 2.0 + (plane.x(lo) - cx) * scale);
		}

		private float sy(double la) {
			return (float) (getHeight() / 2.0 - (plane.y(la) - cy) * scale);
		}

		private Path path(double[] poly) {
			Path p = new Path();
			for (int i = 0; i + 1 < poly.length; i += 2) {
				if (i == 0) p.moveTo(sx(poly[1]), sy(poly[0]));
				else p.lineTo(sx(poly[i + 1]), sy(poly[i]));
			}
			p.close();
			return p;
		}

		@Override
		protected void onDraw(Canvas c) {
			// while a point is dragged the picture stays still
			if (drag < 0) fit();
			List<Part> l = all();
			for (int i = 0; i < l.size(); i++) {
				Part p = l.get(i);
				if (p.poly == null || p.poly.length < 6) continue;
				boolean bad = wrong(p);
				paint.setStyle(Paint.Style.FILL);
				paint.setColor(bad ? 0x66C0392B : PASTEL[i % PASTEL.length]);
				c.drawPath(path(p.poly), paint);
			}
			paint.setStyle(Paint.Style.STROKE);
			paint.setStrokeWidth(k.dp * 3);
			paint.setColor(0xFFDA9B00);
			c.drawPath(path(parcel), paint);
			float ts = k.px(13);
			for (int i = 0; i < l.size(); i++) {
				Part p = l.get(i);
				if (p.poly == null || p.poly.length < 6 || view == PART && p == open && wrong(p)) continue;
				double[] mid = Crops.centre(p.poly);
				paint.setStyle(Paint.Style.FILL);
				paint.setColor(0xFF111111);
				paint.setTextAlign(Paint.Align.CENTER);
				paint.setTextSize(ts);
				c.drawText("" + p.sub.code, sx(mid[1]), sy(mid[0]) - ts * 0.15f, paint);
				c.drawText(ha(haOf(p.poly)), sx(mid[1]), sy(mid[0]) + ts, paint);
			}
			// ground left free
			if (view == SETUP && !freed.isEmpty() && !complete()) {
				double[] mid = Crops.centre(region);
				paint.setStyle(Paint.Style.FILL);
				paint.setColor(k.ink);
				paint.setTextAlign(Paint.Align.CENTER);
				paint.setTextSize(ts);
				c.drawText(Tr.t("free", "liber"), sx(mid[1]), sy(mid[0]), paint);
			}
			Part o = view == PART ? open : null;
			if (o == null && view == SETUP) for (Part p : draft) if (p.field != null && p.field.hasFocus()) o = p;
			if (o != null && o.poly != null) {
				boolean bad = wrong(o);
				paint.setStyle(Paint.Style.STROKE);
				paint.setStrokeWidth(k.dp * 2);
				paint.setColor(bad ? 0xFFC0392B : 0xFF111111);
				if (bad) paint.setPathEffect(new android.graphics.DashPathEffect(new float[] { k.dp * 6, k.dp * 4 }, 0));
				if (o.poly.length >= 4) c.drawPath(path(o.poly), paint);
				paint.setPathEffect(null);
				for (int i = 0; i + 1 < o.poly.length; i += 2) {
					float x = sx(o.poly[i + 1]), y = sy(o.poly[i]);
					if (view == PART && pick == i / 2) {
						paint.setStyle(Paint.Style.FILL);
						paint.setColor(0x44000000);
						c.drawCircle(x, y, k.px(18), paint);
					}
					paint.setStyle(Paint.Style.FILL);
					paint.setColor(0xFFFFFFFF);
					c.drawCircle(x, y, k.px(10), paint);
					paint.setStyle(Paint.Style.STROKE);
					paint.setStrokeWidth(k.dp * 2);
					paint.setColor(bad ? 0xFFC0392B : 0xFF111111);
					c.drawCircle(x, y, k.px(10), paint);
					paint.setStyle(Paint.Style.FILL);
					paint.setColor(0xFF111111);
					paint.setTextAlign(Paint.Align.CENTER);
					paint.setTextSize(k.px(11));
					c.drawText("" + (i / 2 + 1), x, y + k.px(4), paint);
				}
			}
			if (view == PART && fresh()) {
				paint.setStyle(Paint.Style.FILL);
				paint.setColor(0xFF2F6FE4);
				c.drawCircle(sx(fixLon), sy(fixLat), k.px(6), paint);
			}
		}

		@Override
		public boolean onTouchEvent(MotionEvent e) {
			float x = e.getX(), y = e.getY();
			int am = e.getActionMasked();
			if (am == MotionEvent.ACTION_DOWN) {
				downX = x;
				downY = y;
				drag = -1;
				dragged = false;
				if (view == PART && open.poly != null) {
					float best = k.px(26);
					for (int i = 0; 2 * i + 1 < open.poly.length; i++) {
						float d = (float) Math.hypot(sx(open.poly[2 * i + 1]) - x, sy(open.poly[2 * i]) - y);
						if (d < best) {
							best = d;
							drag = i;
						}
					}
					if (drag >= 0) {
						with = links(open, drag);
						getParent().requestDisallowInterceptTouchEvent(true);
					}
				}
				return true;
			}
			if (am == MotionEvent.ACTION_MOVE && drag >= 0 && (dragged || Math.hypot(x - downX, y - downY) > k.px(6))) {
				dragged = true;
				double px = cx + (x - getWidth() / 2.0) / scale, py = cy - (y - getHeight() / 2.0) / scale;
				double[] ll = plane.latLon(px, py);
				// onto the parcel's corners and sides when close, never outside
				List<double[]> around = plane.flat(parcel);
				double near = k.px(10) / scale;
				boolean snapped = false;
				for (int i = 0; i < around.size(); i++)
					if (Math.hypot(around.get(i)[0] - px, around.get(i)[1] - py) <= near) {
						ll = new double[] { parcel[2 * i], parcel[2 * i + 1] };
						snapped = true;
					}
				if (!snapped && (!SplitShape.inside(around, px, py) || SplitShape.toEdge(around, px, py) <= near)) ll = Crops.onEdge(parcel, ll[0], ll[1]);
				move(drag, ll[0], ll[1], with);
				update();
				return true;
			}
			if (am == MotionEvent.ACTION_UP || am == MotionEvent.ACTION_CANCEL) {
				boolean tap = am == MotionEvent.ACTION_UP && !dragged && Math.hypot(x - downX, y - downY) < k.px(10);
				int at = drag;
				drag = -1;
				if (view == PART) {
					if (dragged) SplitWindow.this.draw();
					else if (tap) {
						if (at >= 0) {
							pick = pick == at ? -1 : at;
							SplitWindow.this.draw();
						}
					}
				} else if (tap) {
					double px = cx + (x - getWidth() / 2.0) / scale, py = cy - (y - getHeight() / 2.0) / scale;
					for (Part p : all())
						if (p.poly != null && SplitShape.inside(plane.flat(p.poly), px, py)) {
							openPart(p, false);
							break;
						}
					performClick();
				}
				return true;
			}
			return true;
		}

		@Override
		public boolean performClick() {
			return super.performClick();
		}
	}

	/** The window itself (the (?) button is shown while it is on top). */
	View window() {
		return page.scrim;
	}
}
