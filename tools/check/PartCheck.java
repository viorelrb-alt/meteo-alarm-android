import java.nio.file.*;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Villages;

/** v3.026.01: a village apart from its town keeps its name. Run: see the line below, in the repo root.
 *  javac -d /tmp/part src/ro/meteoalarm/android/core/*.java tools/check/PartCheck.java && java -cp /tmp/part PartCheck */
public class PartCheck {
	static int bad;

	static void is(Villages v, String what, double la, double lo, String town, String want) {
		Cities.City c = v.part(la, lo, town);
		String got = c == null ? null : c.name;
		boolean ok = want == null ? got == null : want.equals(got);
		if (!ok) bad++;
		System.out.println((ok ? "OK   " : "FAIL ") + what + ": " + town + " -> " + (got == null ? town : got));
	}

	public static void main(String[] a) throws Exception {
		Villages v = new Villages(new String(Files.readAllBytes(Paths.get("assets/villages.txt")), "UTF-8"));
		is(v, "in Slobozia Noua", 44.6010, 27.3909, "Slobozia", "Slobozia Nouă");
		is(v, "500 m from its centre", 44.6055, 27.3909, "Slobozia", "Slobozia Nouă");
		is(v, "Slobozia centre", 44.5636, 27.3618, "Slobozia", null);
		is(v, "already named", 44.6010, 27.3909, "Slobozia Nouă", null);
		is(v, "no diacritics from the service", 44.6010, 27.3909, "Slobozia Noua", null);
		is(v, "district near a town centre", 45.2029, 24.2431, "Băile Olănești", null);
		is(v, "Bucharest centre", 44.4361, 26.1027, "București", null);
		is(v, "town not in the list", 44.6010, 27.3909, "Altundeva", null);
		System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
		System.exit(bad == 0 ? 0 : 1);
	}
}
