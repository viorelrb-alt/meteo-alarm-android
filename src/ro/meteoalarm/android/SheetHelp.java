package ro.meteoalarm.android;

import android.app.Activity;
import android.app.AlertDialog;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.023.03 (Viorel 28.12: help wherever it was missing): the (?) in the title row of the Farmer windows. The texts
 * are the ones of Help and of the tutorial.
 */
final class SheetHelp {
	private SheetHelp() {
	}

	/** The explanation of the window whose icon is ICON and title is TITLE; null: none. */
	static String of(String icon, String title) {
		if (icon == null) return null;
		if (icon.equals("mountain")) return title.equals(Tr.t("Terrain", "Terenul")) ? PlotPage.helpTerrainWindow() + "\n\n" + PlotPage.helpGround() : PlotPage.helpGround();
		if (icon.equals("parceldata")) return PlotPage.helpTerrainWindow() + "\n\n" + Tr.t("Soil data are Open-Meteo model estimates, not measurements; nearby parcels can show the same values.",
				"Datele solului sunt estimări ale modelului Open-Meteo, nu măsurători; parcelele apropiate pot avea aceleași valori.");
		if (icon.equals("history")) return Tr.t("The seasons of the parcel, the comparison between them, all the records and the exports.",
					"Sezoanele parcelei, compararea lor, toate înregistrările și exporturile.");
		if (icon.equals("transfer")) return Tr.t("On the Parcels page, 📲 at the top. Backup copy: Save, Export to Google Drive or Send; automatic every 14 days, monthly or every 2 months, kept by the app (the last 4; lost if the app is removed). “Import from a copy” shows them. If the data changed and was not exported, a notification and a box at the top of ⚙︎ remind you (orange, later red). Export / Import also moves towns and settings.",
				"Pe pagina Parcele, 📲 de sus. Copie de rezervă: Salvează, Exportă în Google Drive sau Trimite; automată la 14 zile, lunar sau la 2 luni, păstrată de aplicație (ultimele 4; se pierd dacă o ștergi). „Importă dintr-o copie” le arată. Dacă datele s-au schimbat și nu le-ai exportat, o notificare și o casetă sus în ⚙︎ îți amintesc (portocalie, apoi roșie). Export / Import mută și localitățile și setările.") + " " + Tr.t("Export to Google Drive opens the Drive app straight away. At your first “Save a copy”, the app asks once for the folder; after that “Import from a copy” lists every copy in it, newest first.",
				"Exportă în Google Drive deschide direct aplicația Drive. La prima „Salvează o copie”, aplicația îți cere o dată folderul; de atunci „Importă dintr-o copie” arată toate copiile din el, cele mai noi primele.") + " " + Tr.t("The trial parcels (PROBĂ) are not in the automatic copies; a copy you make yourself keeps them.", "Parcelele de probă (PROBĂ) nu intră în copiile automate; o copie făcută de tine le păstrează.");
		if (icon.equals("pencil")) return PlotPage.helpEditPoints() + "\n\n" + PlotPage.helpSplitPoints();
		if (icon.equals("split")) return PlotPage.helpSplitAreas();
		if (icon.equals("tally")) return DemoPage.countText(); // v3.040
		if (icon.equals("eye")) return Tr.t("When the crop should be ripe (growing degrees from sowing, or the date you set), the parcel's page and a notification ask once; Not yet asks again in 7 days. Yes records the harvest and the subparcel is ready for a new crop.",
				"Când cultura ar trebui să fie coaptă (gradele-zile de la semănat sau data pusă de tine), pagina parcelei și o notificare întreabă o dată; Încă nu întreabă din nou peste 7 zile. Da notează recolta, iar subparcela e gata pentru o nouă cultură.");
		if (icon.equals("upload") && title.startsWith(Tr.t("Export", "Exportă"))) return Tr.t("PDF · CSV saves the summary, the next 72 hours and the days in Downloads; the PDF also has the treatment register.", "PDF · CSV salvează rezumatul, următoarele 72 de ore și zilele în Descărcări; PDF-ul are și registrul de tratamente.") + " " + Tr.t("Export all (CSV, ZIP) saves all of the parcel's data in one archive: the log, the treatments, the irrigation, the weather days, the harvests and the seasons, as tables for Excel.", "Export tot (CSV, ZIP) salvează toate datele parcelei într-o arhivă: jurnalul, tratamentele, irigările, vremea pe zile, recoltele și sezoanele, ca tabele pentru Excel.");
		if (icon.equals("log") && title.startsWith(Tr.t("Trial log", "Jurnal de probă"))) return Tr.t("The Trial log, opened from the example parcels screen, records only what Fermier 3.0 does. Save it on the phone and send it for analysis.",
				"Jurnalul de probă, deschis din ecranul parcelelor de exemplu, notează doar ce face Fermier 3.0. Îl salvezi în telefon și îl trimiți pentru analiză.");
		if (icon.equals("parcel")) return null;
		return Tr.t("In Statistics, under RECORD, you add Irrigation, Measurement, Treatment and Note, each with its date. They feed the water balance and the pre-harvest interval.",
				"În Statistici, sub ÎNREGISTREAZĂ, adaugi Irigare, Măsurătoare, Tratament și Notă, fiecare cu data ei. Ele intră în bilanțul apei și în timpul de pauză.") + "\n\n" + Tr.t("At the top, on every tab: choose the parcel and what you note (spraying, sowing, harvest, irrigation, measurement, note). Right after saving, Undo takes it back.",
					"Sus, pe toate filele: alegi parcela și ce notezi (stropit, semănat, recoltat, irigare, măsurătoare, notă). Imediat după salvare, Anulează îl ia înapoi.");
	}

	static String quakes() {
		return Tr.t("⚙︎ › Earthquakes: a tap on a quake's square or title opens it on the whole screen; in landscape the map at the left, the information at the right.", "⚙︎ › Cutremure: atingerea pătratului sau a titlului unui cutremur îl deschide pe tot ecranul; în peisaj harta în stânga, informațiile în dreapta.") + "\n\n" + Tr.t("The Earthquakes page opens at once with the last saved lists; ↻ turns while they update.", "Pagina Cutremure se deschide imediat cu ultimele liste salvate; ↻ se rotește cât timp se actualizează.");
	}

	static String lists() {
		return Tr.t("⚙︎ › Locations › Town lists: the countries whose lists are on the phone. Check now reads GitHub at once and says what changed. Add a country downloads a list before a trip; the bin deletes it (your saved towns stay). A list that came by itself on arrival is deleted after 60 days without use; the switch turns that download off.",
				"⚙︎ › Locații › Liste de localități: țările ale căror liste sunt în telefon. Verifică acum citește GitHub pe loc și spune ce s-a schimbat. Adaugă o țară descarcă o listă înainte de drum; coșul o șterge (localitățile tale salvate rămân). O listă venită singură la sosire se șterge după 60 de zile fără folosire; comutatorul oprește acea descărcare.");
	}

	static String backup() {
		return Tr.t("On the Parcels page, 📲 at the top. Backup copy: Save, Export to Google Drive or Send; automatic every 14 days, monthly or every 2 months, kept by the app (the last 4; lost if the app is removed). “Import from a copy” shows them. If the data changed and was not exported, a notification and a box at the top of ⚙︎ remind you (orange, later red). Export / Import also moves towns and settings.",
				"Pe pagina Parcele, 📲 de sus. Copie de rezervă: Salvează, Exportă în Google Drive sau Trimite; automată la 14 zile, lunar sau la 2 luni, păstrată de aplicație (ultimele 4; se pierd dacă o ștergi). „Importă dintr-o copie” le arată. Dacă datele s-au schimbat și nu le-ai exportat, o notificare și o casetă sus în ⚙︎ îți amintesc (portocalie, apoi roșie). Export / Import mută și localitățile și setările.") + " " + Tr.t("Export to Google Drive opens the Drive app straight away. At your first “Save a copy”, the app asks once for the folder; after that “Import from a copy” lists every copy in it, newest first.",
				"Exportă în Google Drive deschide direct aplicația Drive. La prima „Salvează o copie”, aplicația îți cere o dată folderul; de atunci „Importă dintr-o copie” arată toate copiile din el, cele mai noi primele.") + " " + Tr.t("The trial parcels (PROBĂ) are not in the automatic copies; a copy you make yourself keeps them.", "Parcelele de probă (PROBĂ) nu intră în copiile automate; o copie făcută de tine le păstrează.");
	}

	static String settings() {
		return Tr.t("⚙︎ opens the settings.", "⚙︎ deschide setările.");
	}

	static String log() {
		return Tr.t("What the app did, with the time: its size, lines and errors. See the log opens the lines (All, Errors, Today, Yesterday; a long touch copies a line); Share and Save are at the bottom.",
				"Ce a făcut aplicația, cu ora: mărimea, liniile și erorile. Vezi jurnalul deschide liniile (Toate, Erori, Azi, Ieri; atingerea lungă copiază o linie); Trimite și Salvează sunt jos.") + " " + Tr.t("Save opens where you saved last time.", "Salvează se deschide unde ai salvat data trecută.");
	}

	static String update() {
		return Tr.t("⚙︎ › Alerts & behaviour › Update mode ▾: From the browser (at first) or From the app. From the app: the next update is the version that may install apps; Play Protect reports it as harmful, tap Install anyway. Then Install starts the install itself; you only confirm it. After a new download, the old APK goes to the bin.",
				"⚙︎ › Alerte & Comportament › Mod actualizare ▾: Din browser (la început) sau Din aplicație. Din aplicație: următoarea actualizare e versiunea care poate instala aplicații; Play Protect o raportează ca dăunătoare, apasă Instalează oricum. Apoi Instalează pornește singur instalarea; tu doar o confirmi. După o descărcare nouă, APK-ul vechi trece în coșul de gunoi.");
	}

	static String bin() {
		return Tr.t("The bin keeps deleted parcels 15 days; its red dot counts them.", "Coșul păstrează parcelele șterse 15 zile; bulina roșie le numără.");
	}

	static String sources() {
		return Tr.t("The data, maps, icons, font and methods the app uses.",
				"Datele, hărțile, iconurile, fontul și metodele folosite de aplicație.");
	}

	/** A (?) for the title row of a window: 48 x 44 dp; a tap shows TEXT. */
	static android.view.View button(final Activity a, final boolean dark, final String title, final String text) {
		HelpButton q = new HelpButton(a, dark);
		q.setOnClickListener(new android.view.View.OnClickListener() {
			public void onClick(android.view.View v) {
				show(a, dark, title, text);
			}
		});
		float d = a.getResources().getDisplayMetrics().density;
		q.setLayoutParams(new android.widget.LinearLayout.LayoutParams(Math.round(48 * d), Math.round(44 * d)));
		return q;
	}

	/**
	 * v3.030.06 (Viorel 30.12): a (?) for the title row of a panel whose zones are marked with Tour.mark: a tap walks through
	 * the zones that are on the screen now; none: the TEXT, as before. The card goes over the activity's content.
	 */
	static android.view.View tourButton(final Activity a, final boolean dark, final String title, final String text, final java.util.List<Tour.Step> steps) {
		HelpButton q = new HelpButton(a, dark);
		q.setOnClickListener(new android.view.View.OnClickListener() {
			public void onClick(android.view.View v) {
				android.widget.FrameLayout root = (android.widget.FrameLayout) a.findViewById(android.R.id.content);
				java.util.List<Tour.Step> l = new java.util.ArrayList<Tour.Step>();
				for (Tour.Step st : steps) {
					android.view.View z = st.mark == null || st.mark.length() == 0 ? null : Tour.find(root, st.mark);
					if (z != null && z.isShown()) l.add(st);
				}
				if (l.isEmpty()) {
					show(a, dark, title, text);
					return;
				}
				final android.view.View ft = Tour.find(root, "st_foot");
				// a window (a Sheet) that is open keeps to the left column while the tour runs, sideways on a phone
				final android.widget.FrameLayout fr = root;
				if (Tour.makeRoom(root)) UiKit.turnAll(root);
				Tour tr = new Tour(a, root, dark, l, new Tour.Driver() {
					public void prepare(Tour.Step st, Runnable ready) {
						ready.run();
					}

					public android.graphics.RectF rect(Tour.Step st, float bottom) {
						return null;
					}

					public void ended() {
						if (Tour.besideW() > 0) {
							Tour.giveBack();
							UiKit.turnAll(fr);
						}
					}
				});
				// the Settings bar floats over the end of the page when it is sideways: the rings stay above it
				if (ft != null && ft.isShown() && ft.getWidth() < root.getWidth() * 0.8f) {
					int[] xy = new int[2];
					ft.getLocationInWindow(xy);
					tr.floor = xy[1];
					tr.floorSkip = "st_system"; // the bar itself is a part of the tour
				}
				tr.start(0);
			}
		});
		float d = a.getResources().getDisplayMetrics().density;
		q.setLayoutParams(new android.widget.LinearLayout.LayoutParams(Math.round(48 * d), Math.round(44 * d)));
		return q;
	}

	static void show(Activity a, boolean dark, String title, String text) {
		AlertDialog.Builder b = new AlertDialog.Builder(a, dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
		b.setTitle(title);
		b.setMessage(text);
		b.setPositiveButton(Tr.t("Close", "Închide"), null);
		Dlg.show(b);
	}
}
