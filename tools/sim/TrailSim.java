import java.io.File;
import ro.meteoalarm.android.core.Trail;
import ro.meteoalarm.android.core.TrailReturn;

/** v2.340: simulated GPS walks for Trail and TrailReturn (a PC test, not part of the app). Run: tools/sim/run.sh */
public final class TrailSim {
	static int fails;

	static void check(String what, boolean ok) {
		System.out.println((ok ? "OK    " : "GREȘIT ") + what);
		if (!ok) fails++;
	}

	static final double LA0 = 44.2, LO0 = 27.3, M_LA = 1 / 110540.0, M_LO = 1 / (111320 * Math.cos(Math.toRadians(44.2)));

	public static void main(String[] a) throws Exception {
		File f = File.createTempFile("urma", ".txt");
		f.delete();
		// 1. a 2-hour walk east at 1.4 m/s, a fix every 5 s
		Trail t = new Trail(f);
		long now = 1000000L;
		double x = 0;
		for (int s = 0; s < 7200; s += 5) {
			x += 1.4 * 5;
			t.offer(LA0, LO0 + x * M_LO, 8, now + s * 1000L);
		}
		check("mers 2 ore: puncte 0 și câte unul la ~10 min (acum " + t.size() + ", cer 12-14)", t.size() >= 12 && t.size() <= 14);
		boolean spaced = true;
		for (int i = 1; i < t.size(); i++) spaced &= t.pts.get(i).time - t.pts.get(i - 1).time >= Trail.EVERY_MS;
		check("între puncte cel puțin 10 minute", spaced);
		// 2. standing still 30 min: nothing new
		int n0 = t.size();
		long t0 = now + 7200 * 1000L;
		for (int s = 0; s < 1800; s += 5) t.offer(LA0, LO0 + x * M_LO + (s % 3) * 3 * M_LO, 10, t0 + s * 1000L);
		check("stă pe loc 30 min: cel mult un punct (locul unde s-a oprit), apoi nimic", t.size() <= n0 + 1);
		int n1 = t.size();
		// 2b. bad accuracy never saved
		check("fix cu precizie 300 m nu se salvează", !t.offer(LA0 + 0.01, LO0, 300, t0 + 2000000L));
		// 3. closed and read again
		Trail again = new Trail(f);
		check("proces închis: toate " + n1 + " puncte la loc din fișier", again.size() == n1 && Math.abs(again.pts.get(3).lo - t.pts.get(3).lo) < 1e-5);
		// 4. stop and resume: the point after the pause has a gap
		again.pause();
		check("după pauză, un fix la 20 m nu se salvează", !again.offer(LA0, LO0 + (x + 20) * M_LO, 8, t0 + 3000000L));
		check("după pauză, la 400 m se salvează imediat (fără 10 min)", again.offer(LA0, LO0 + (x + 400) * M_LO, 8, t0 + 3010000L));
		check("punctul de după pauză are gol", again.pts.get(again.size() - 1).gap);
		check("punctul următor nu mai are gol", !(again.offer(LA0, LO0 + (x + 900) * M_LO, 8, t0 + 3010000L + Trail.EVERY_MS + 1000)) || !again.pts.get(again.size() - 1).gap);
		Trail rd = new Trail(f);
		check("gol păstrat în fișier", rd.pts.get(n1).gap);
		// 5. return along the trail to point 2: passes, no false alarm, arrival
		Trail tr = new Trail(null);
		for (int i = 0; i < 6; i++) tr.pts.add(new Trail.Pt(LA0, LO0 + i * 700 * M_LO, now + i * 600000L, false));
		TrailReturn r = new TrailReturn(tr, 2);
		double px = 5 * 700 + 5;
		int passed = 0, alarms = 0;
		boolean done = false;
		for (int s = 0; s < 4000 && !done; s += 5) {
			px -= 1.4 * 5;
			int ev = r.update(LA0, LO0 + px * M_LO, 8, false);
			if (ev == TrailReturn.PASSED) passed++;
			if (ev == TrailReturn.SUSPECT || ev == TrailReturn.DEVIATION) alarms++;
			if (ev == TrailReturn.DONE) done = true;
		}
		check("întoarcere 5→2: punctele 5, 4, 3 anunțate (" + passed + "), 2 = sosire", passed == 3 && done);
		check("întoarcere pe urmă: nicio alarmă falsă", alarms == 0);
		// 6. one wild fix (500 m north) is not a deviation
		r = new TrailReturn(tr, 2);
		px = 5 * 700 + 5;
		alarms = 0;
		int dev = 0;
		for (int s = 0; s < 600; s += 5) {
			px -= 1.4 * 5;
			double la = LA0;
			if (s == 200) la += 500 * M_LA;
			int ev = r.update(la, LO0 + px * M_LO, 8, false);
			if (ev == TrailReturn.DEVIATION) dev++;
		}
		check("o singură eroare GPS de moment: fără „Ai deviat”", dev == 0 && r.state != TrailReturn.DEVIATED);
		// 7. wrong way: walks away from the next point for a long time; deviation after 3 fixes; then turns back
		r = new TrailReturn(tr, 2);
		px = 5 * 700 + 5;
		int fixes = 0, devAt = -1, backAt = -1;
		boolean verify = false;
		for (int i = 0; i < 20; i++) {
			px += 1.4 * 5 * 6; // east, away, a fix every 30 s
			int ev = r.update(LA0, LO0 + px * M_LO, 8, false);
			if (ev == TrailReturn.SUSPECT) verify = true;
			if (ev == TrailReturn.DEVIATION && devAt < 0) devAt = i;
		}
		check("sens greșit: întâi „verific”, apoi „ai deviat” (la fixul " + devAt + ")", verify && devAt >= 0 && devAt <= 8);
		for (int i = 0; i < 20 && backAt < 0; i++) {
			px -= 1.4 * 5 * 6;
			int ev = r.update(LA0, LO0 + px * M_LO, 8, false);
			if (ev == TrailReturn.BACK) backAt = i;
		}
		check("se întoarce: revine la „pe calea corectă” (fixul " + backAt + ")", backAt >= 0 && r.state == TrailReturn.OK);
		// 8. a road way that says "on the road" overrides the distance
		r = new TrailReturn(tr, 2);
		px = 5 * 700 + 5;
		dev = 0;
		for (int i = 0; i < 20; i++) {
			px += 1.4 * 5 * 6;
			if (r.update(LA0, LO0 + px * M_LO, 8, true) == TrailReturn.DEVIATION) dev++;
		}
		check("drum cunoscut spune „pe traseu”: fără alarmă", dev == 0);
		// 9. start in the middle: the nearest point is next
		r = new TrailReturn(tr, 1);
		r.start(LA0, LO0 + (3 * 700 + 100) * M_LO);
		check("pornit între punctele 3 și 4: următorul e 4 sau 3 (acum " + r.next + ")", r.next == 3);
		f.delete();
		System.out.println(fails == 0 ? "TOATE PROBELE TRECUTE" : fails + " PROBE GREȘITE");
		System.exit(fails == 0 ? 0 : 1);
	}
}
