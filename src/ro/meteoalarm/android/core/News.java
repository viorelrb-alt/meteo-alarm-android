package ro.meteoalarm.android.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * v3.029 (Viorel 29.12): "What's new" in short. First at most 3 new functions and a few generic
 * lines, gathered from everything after the version the phone had; the full list is under "Details".
 */
public final class News {
	/** The new functions shown in the short text, at most. */
	public static final int TOP = 3;

	/** The short text: rows of new functions and generic lines, each once. */
	public static final class Short {
		public final List<String> features = new ArrayList<String>();
		public final List<String> improvements = new ArrayList<String>();
		/** The change-log block without the "»+ " and "»* " lines. */
		public String[] rest;
	}

	private News() {
	}

	private static boolean after(String version, String from) {
		return from == null || from.length() == 0 || Release.compare(version, from) > 0;
	}

	/**
	 * The first block of the change log: "»+ VERSION @icon Name|text" a new function (the most useful
	 * first), "»* VERSION text" a generic line. Those after version FROM are taken; when none is (the
	 * same version is on the phone already), all of them. A block without such lines gives null.
	 */
	public static Short shortText(String[] block, String from) {
		List<String[]> plus = new ArrayList<String[]>(), star = new ArrayList<String[]>();
		List<String> rest = new ArrayList<String>();
		for (String l : block) {
			boolean p = l.startsWith("»+ "), s = l.startsWith("»* ");
			if (!p && !s) {
				rest.add(l);
				continue;
			}
			String[] v = l.substring(3).trim().split(" ", 2);
			if (v.length == 2) (p ? plus : star).add(v);
		}
		if (plus.isEmpty() && star.isEmpty()) return null;
		boolean any = false;
		for (String[] v : plus) any |= after(v[0], from);
		for (String[] v : star) any |= after(v[0], from);
		String since = any ? from : null;
		Short r = new Short();
		for (String[] v : plus) if (r.features.size() < TOP && after(v[0], since)) r.features.add(v[1]);
		Set<String> lines = new LinkedHashSet<String>();
		for (String[] v : star) if (after(v[0], since)) lines.add(v[1]);
		r.improvements.addAll(lines);
		r.rest = rest.toArray(new String[0]);
		return r;
	}

	/** The news of a release, for the window before an update: the short lines and the full list. */
	public static final class Notes {
		public final List<String> features = new ArrayList<String>();
		/** Generic lines as keys: "ui", "fix", "data". */
		public final List<String> improvements = new ArrayList<String>();
		public final List<String> all = new ArrayList<String>();
	}

	/**
	 * The "## LANGUAGE" part of the release notes (English when there is none): after "### " come the
	 * blocks "#### vVERSION" with "+ " new functions, "* " generic keys and "- " the full list. The
	 * blocks after version FROM are gathered. Null when the notes have no such blocks. Apps before
	 * v3.029 stop at the "### " line, so they show only the short text above it.
	 */
	public static Notes fromNotes(String notes, String language, String from) {
		if (notes == null) return null;
		Notes r = read(notes, language, from);
		return r != null || "English".equals(language) ? r : read(notes, "English", from);
	}

	private static Notes read(String notes, String language, String from) {
		Notes r = new Notes();
		Set<String> generic = new LinkedHashSet<String>();
		boolean in = false, take = false;
		for (String line : notes.replace("\r", "").split("\n")) {
			String t = line.trim();
			if (t.startsWith("## ")) {
				in = t.substring(3).trim().equals(language);
				take = false;
				continue;
			}
			if (!in) continue;
			if (t.startsWith("#### v")) {
				take = after(t.substring(6).trim(), from);
				continue;
			}
			if (!take) continue;
			if (t.startsWith("+ ")) {
				if (r.features.size() < TOP) r.features.add(t.substring(2));
			} else if (t.startsWith("* ")) generic.add(t.substring(2).trim());
			else if (t.startsWith("- ")) r.all.add(t.substring(2));
		}
		r.improvements.addAll(generic);
		return r.features.isEmpty() && r.improvements.isEmpty() && r.all.isEmpty() ? null : r;
	}
}
