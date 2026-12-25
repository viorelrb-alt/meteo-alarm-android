package ro.meteoalarm.android.core;

/**
 * Drawing surface in canvas units (the screen is 758 units wide). Text sizes are FBInk px as on
 * the Kindle: the line height, about 1.12 x the em size, with the baseline 0.81 px below TOP.
 */
public interface Gfx {
	int BLACK = 0xFF000000, WHITE = 0xFFFFFFFF, GRAYD = 0xFFDDDDDD, GRAYA = 0xFFAAAAAA, GRAY5 = 0xFF555555;

	void rect(float x, float y, float w, float h, int color);

	void roundRect(float x, float y, float w, float h, float r, int color);

	/** Text with its top (line top, not the glyph top) at TOP and its left edge at LEFT. */
	void text(boolean bold, float px, float top, float left, String s, int color);

	float width(boolean bold, float px, String s);

	/**
	 * A black-on-white image of the app's assets (icons/…, ui/…) scaled to W x H and drawn in
	 * COLOR: the dark pixels are the shape, white is see-through.
	 */
	void icon(String asset, float x, float y, float w, float h, int color);

	/**
	 * v3.70: the part SX SY SW SH (pixels) of the asset (black-on-white like ICON) drawn in X Y W H
	 * in COLOR, ALPHA (0..1) opaque, turned ROT degrees around PX PY.
	 */
	void sprite(String asset, int sx, int sy, int sw, int sh, float x, float y, float w, float h, int color, float alpha, float rot, float px, float py);

	/** v5.10: part SX SY SW SH of a colour picture ASSET (its own colours) into X Y W H, at ALPHA. */
	void image(String asset, int sx, int sy, int sw, int sh, float x, float y, float w, float h, float alpha);

	void arc(float cx, float cy, float r, float startDeg, float sweepDeg, float stroke, int color);

	void poly(float[] xy, int color);

	/**
	 * v5.30: frosted glass over the polygon XY: what is drawn under it blurred, TINT over that
	 * and a thin EDGE line around it.
	 */
	void frost(float[] xy, int tint, int edge);

	/** From now on draw only inside X Y W H, until unclip. */
	void clip(float x, float y, float w, float h);

	void unclip();

	/**
	 * v2.340: from now on draw into a separate transparent layer over X Y W H (inside a clip); layerFade() puts it
	 * back on the screen with the chosen edges melting into transparent (the boxes themselves become transparent).
	 */
	void layerBegin(float x, float y, float w, float h);

	/** Ends the layer of layerBegin(): the edges START (left or top) and END (right or bottom) fade over LEN units. */
	void layerFade(float x, float y, float w, float h, boolean horizontal, float len, boolean start, boolean end);
}
