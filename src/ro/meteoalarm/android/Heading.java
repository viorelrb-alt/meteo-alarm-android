package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/** v2.310: which way the phone points (degrees from north), for the map drawn without internet; as the main screen's compass. */
final class Heading implements SensorEventListener {
	private final Activity a;
	private final Runnable changed;
	private final float[] rot = new float[9];
	private boolean on;
	private float smooth = Float.NaN;
	/** NaN: no compass on this phone, or not known yet. */
	float deg = Float.NaN;

	Heading(Activity a, Runnable changed) {
		this.a = a;
		this.changed = changed;
	}

	void listen(boolean want) {
		if (want == on) return;
		SensorManager m = (SensorManager) a.getSystemService(Context.SENSOR_SERVICE);
		Sensor s = m == null ? null : m.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
		if (s == null) return;
		on = want;
		if (on) m.registerListener(this, s, SensorManager.SENSOR_DELAY_UI);
		else m.unregisterListener(this);
	}

	public void onSensorChanged(SensorEvent e) {
		SensorManager.getRotationMatrixFromVector(rot, e.values);
		int r = a.getWindowManager().getDefaultDisplay().getRotation();
		float ux = r == 1 ? 1 : r == 3 ? -1 : 0, uy = r == 0 ? 1 : r == 2 ? -1 : 0, vx, vy;
		if (Math.abs(rot[8]) > 0.7f) {
			vx = rot[0] * ux + rot[1] * uy;
			vy = rot[3] * ux + rot[4] * uy;
		} else {
			vx = -rot[2];
			vy = -rot[5];
		}
		float h = ((float) Math.toDegrees(Math.atan2(vx, vy)) + 360) % 360;
		if (Float.isNaN(smooth)) smooth = h;
		else smooth = (smooth + ((h - smooth + 540) % 360 - 180) * 0.2f + 360) % 360;
		if (Float.isNaN(deg) || Math.abs((smooth - deg + 540) % 360 - 180) > 2) {
			deg = smooth;
			changed.run();
		}
	}

	public void onAccuracyChanged(Sensor s, int acc) {
	}
}
