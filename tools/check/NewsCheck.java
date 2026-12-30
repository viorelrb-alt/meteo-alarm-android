import ro.meteoalarm.android.core.News;
import ro.meteoalarm.android.core.Release;
import java.nio.file.*;

/** v3.029.01: what apps before and after v3.029 take from dist/notes-v3.029.01.md, and the short text from the change log. */
public class NewsCheck {
	static int bad;

	static void ok(boolean b, String what) {
		if (!b) {
			bad++;
			System.out.println("FAIL " + what);
		}
	}

	public static void main(String[] args) throws Exception {
		String notes = new String(Files.readAllBytes(Paths.get("dist/notes-v3.029.01.md")), "UTF-8");
		for (boolean ro : new boolean[] { true, false }) {
			String s = Release.summary(notes, ro);
			System.out.println("--- old app, " + (ro ? "ro" : "en") + ":\n" + s);
			ok(s.equals(ro ? "Îmbunătățiri:\n• Informații mai clare înainte de actualizare" : "Improvements:\n• Clearer information before updating"),
					"old apps see only the short text");
		}
		ok(News.fromNotes(notes, "Deutsch", "3.028.02").features.get(0).startsWith("Neues in Kürze"), "German");
		ok(News.fromNotes(notes, "English (US)", "3.028.02").features.get(0).startsWith("News in short"), "fallback to English");
		News.Notes one = News.fromNotes(notes, "Română", "3.029");
		ok(one.features.isEmpty() && one.improvements.size() == 1 && one.all.size() == 1, "from 3.029 only the interface line");
		ok(News.fromNotes(notes, "Română", "3.029.01") == null, "nothing newer than 3.029.01");
		String now3 = new String(Files.readAllBytes(Paths.get("dist/notes-v3.030.md")), "UTF-8");
		for (String lang : new String[] { "Română", "English", "Deutsch", "Українська", "Malti" }) {
			News.Notes v = News.fromNotes(now3, lang, "3.029.01");
			ok(v != null && v.features.size() == 1 && v.all.size() == 2 && v.improvements.isEmpty(), "3.030 from 3.029.01 in " + lang);
		}
		String fix = new String(Files.readAllBytes(Paths.get("dist/notes-v3.030.01.md")), "UTF-8");
		for (String lang : new String[] { "Română", "English", "Deutsch", "Ελληνικά", "Українська" }) {
			News.Notes v = News.fromNotes(fix, lang, "3.030");
			ok(v != null && v.features.isEmpty() && v.improvements.size() == 1, "3.030.01 from 3.030 only the fixes line in " + lang);
			News.Notes w = News.fromNotes(fix, lang, "3.029.01");
			ok(w != null && w.features.size() == 1 && w.improvements.size() == 1, "3.030.01 from 3.029.01 in " + lang);
		}
		for (boolean ro : new boolean[] { true, false }) System.out.println("--- 3.030, old app:\n" + Release.summary(now3, ro));
		String two = notes.replace("#### v3.029.01\n", "#### v3.030\n+ A\n* ui\n* fix\n- a\n#### v3.029.01\n");
		News.Notes n = News.fromNotes(two, "Română", "3.028.02");
		ok(n.features.size() == 2 && n.improvements.size() == 2 && n.all.size() == 3, "two versions, a generic line once: " + n.improvements);
		ok(News.fromNotes(two, "Română", "3.029.01").features.size() == 1, "only what is newer");
		// The first line of every change log names the version of AndroidManifest.
		String manifest = new String(Files.readAllBytes(Paths.get("AndroidManifest.xml")), "UTF-8");
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("versionName=\"([^\"]+)\"").matcher(manifest);
		ok(m.find(), "versionName in the manifest");
		java.util.regex.Pattern now = java.util.regex.Pattern.compile("v\\." + java.util.regex.Pattern.quote(m.group(1)) + "(?![.\\d])");
		int logs = 0;
		for (java.io.File f : new java.io.File("assets").listFiles()) if (f.getName().startsWith("jurnal-")) {
			logs++;
			ok(now.matcher(Files.readAllLines(f.toPath()).get(0)).find(), "first line of " + f.getName() + " is not v." + m.group(1));
			// only one "current version" line (a merge once left the old one under the new)
			int cur = 0;
			java.util.regex.Pattern curP = java.util.regex.Pattern.compile("^[^»=\\-+*#].* v\\.\\d+\\.\\d+(\\.\\d+)? · \\d\\d\\.\\d\\d\\.\\d{4}$");
			for (String ln : Files.readAllLines(f.toPath())) if (curP.matcher(ln).find()) cur++;
			ok(cur == 1, f.getName() + " has " + cur + " lines with the current version");
		}
		// every version named in the change log is in the notes of the running version, in every language
		{
			java.util.Set<String> vers = new java.util.TreeSet<String>();
			java.util.regex.Pattern vp = java.util.regex.Pattern.compile("^»[+*] (\\d+\\.\\d+(\\.\\d+)?) ");
			for (String ln : Files.readAllLines(Paths.get("assets/jurnal-ro.txt"))) {
				java.util.regex.Matcher vm = vp.matcher(ln);
				if (vm.find() && vm.group(1).compareTo("3.029") >= 0) vers.add(vm.group(1));
			}
			String nt = new String(Files.readAllBytes(Paths.get("dist/notes-v" + m.group(1) + ".md")), "UTF-8");
			String[] secs = nt.split("(?m)^(?=## )");
			for (int q = 1; q < secs.length; q++) for (String v : vers) ok(secs[q].contains("#### v" + v + "\n"), "the notes of " + secs[q].split("\n")[0] + " miss v" + v);
		}
		ok(logs == 28, "28 change logs: " + logs);
		String[] log = Files.readAllLines(Paths.get("assets/jurnal-ro.txt")).toArray(new String[0]);
		for (String from : new String[] { "", "2.200", "3.027", "3.028.02" }) {
			News.Short b = News.shortText(log, from);
			System.out.println("--- from " + from + ": " + b.features + " " + b.improvements);
			ok(b.features.size() >= 1 && b.features.size() <= 3, "1 to 3 functions from " + from);
		}
		ok(News.shortText(log, "3.028.02").features.size() == 3, "from 3.028.02 three functions (v3.031 added the robot)");
		News.Short last = News.shortText(log, "3.029");
		ok(last.features.size() == 3 && last.improvements.size() == 2, "from 3.029 three functions (the robot, the tutorial in windows, the fuller journal), the interface and the fixes lines");
		System.out.println(bad == 0 ? "OK NewsCheck" : bad + " FAIL");
		System.exit(bad == 0 ? 0 : 1);
	}
}
