package ro.meteoalarm.android;

import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/**
 * v2.240 (Viorel 2026-11-30, inventar §8: targetSdk 36): from Android 15 the app's windows are
 * always drawn edge to edge (under the status bar, the camera and the gesture bar). A plain page
 * keeps its content clear of them with this padding; its background still fills the whole screen.
 */
final class Edge {
	private Edge() {}

	/** Pads V by the system bars, the camera cut-out and the keyboard (Android 15+ only; before, the window does it). */
	static void pad(final View v) {
		if (Build.VERSION.SDK_INT < 35) return;
		final int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
		v.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
			public WindowInsets onApplyWindowInsets(View w, WindowInsets in) {
				android.graphics.Insets s = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()), k = in.getInsets(WindowInsets.Type.ime());
				w.setPadding(l + s.left, t + s.top, r + s.right, b + Math.max(s.bottom, k.bottom));
				return in;
			}
		});
		v.requestApplyInsets();
	}
}
