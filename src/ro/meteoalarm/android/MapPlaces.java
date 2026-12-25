package ro.meteoalarm.android;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

import ro.meteoalarm.android.core.Warnings;

/** v2.330 (Viorel 24.12): the places the user saved on the map (a hotel, the car), kept on the phone only. */
final class MapPlaces {
	private MapPlaces() {
	}

	static final class Place {
		final String name;
		final double lat, lon;

		Place(String name, double lat, double lon) {
			this.name = name;
			this.lat = lat;
			this.lon = lon;
		}
	}

	private static SharedPreferences prefs(Context c) {
		return c.getApplicationContext().getSharedPreferences("nav", 0);
	}

	static List<Place> all(Context c) {
		List<Place> l = new ArrayList<Place>();
		String s = prefs(c).getString("places", "");
		for (String line : s.split("\n")) {
			String[] f = line.split("\t");
			if (f.length < 3) continue;
			try {
				l.add(new Place(f[0], Double.parseDouble(f[1]), Double.parseDouble(f[2])));
			} catch (NumberFormatException e) {
				// a damaged line is left out
			}
		}
		return l;
	}

	static Place find(Context c, String name) {
		String k = Warnings.fold(name);
		for (Place p : all(c)) if (Warnings.fold(p.name).equals(k)) return p;
		return null;
	}

	private static void write(Context c, List<Place> l) {
		StringBuilder b = new StringBuilder();
		for (Place p : l) b.append(p.name).append('\t').append(p.lat).append('\t').append(p.lon).append('\n');
		prefs(c).edit().putString("places", b.toString()).apply();
	}

	/** Saves the place under NAME (25 letters at most); a place with the same name is replaced. */
	static void save(Context c, String name, double la, double lo) {
		name = name.replace('\t', ' ').replace('\n', ' ').trim();
		if (name.length() > 25) name = name.substring(0, 25);
		if (name.length() == 0) return;
		String k = Warnings.fold(name);
		List<Place> l = all(c);
		for (int i = l.size() - 1; i >= 0; i--) if (Warnings.fold(l.get(i).name).equals(k)) l.remove(i);
		l.add(new Place(name, la, lo));
		write(c, l);
	}

	static void delete(Context c, String name) {
		String k = Warnings.fold(name);
		List<Place> l = all(c);
		for (int i = l.size() - 1; i >= 0; i--) if (Warnings.fold(l.get(i).name).equals(k)) l.remove(i);
		write(c, l);
	}
}
