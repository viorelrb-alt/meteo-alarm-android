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
		if (icon.equals("layers")) return Tr.t("Soil data are Open-Meteo model estimates, not measurements; nearby parcels can show the same values.",
				"Datele solului sunt estimări ale modelului Open-Meteo, nu măsurători; parcelele apropiate pot avea aceleași valori.");
		if (icon.equals("history")) return Tr.t("The seasons of the parcel, the comparison between them, all the records and the exports.",
					"Sezoanele parcelei, compararea lor, toate înregistrările și exporturile.");
		if (icon.equals("transfer")) return Tr.t("On the Parcels page, ⇄ at the top. Backup copy: Save, Export to Google Drive or Send; automatic every 14 days, monthly or every 2 months, kept by the app (the last 4; lost if the app is removed). Restore shows them. If the data changed and was not exported, a notification and a box at the top of ⚙︎ remind you (orange, later red). Export / Import also moves towns and settings.",
				"Pe pagina Parcele, ⇄ de sus. Copie de rezervă: Salvează, Exportă în Google Drive sau Trimite; automată la 14 zile, lunar sau la 2 luni, păstrată de aplicație (ultimele 4; se pierd dacă o ștergi). „Pune la loc” le arată. Dacă datele s-au schimbat și nu le-ai exportat, o notificare și o casetă sus în ⚙︎ îți amintesc (portocalie, apoi roșie). Export / Import mută și localitățile și setările.");
		if (icon.equals("pencil")) return PlotPage.helpEditPoints() + "\n\n" + PlotPage.helpSplitPoints();
		if (icon.equals("split")) return PlotPage.helpSplitAreas();
		if (icon.equals("eye")) return Tr.t("When the crop should be ripe (growing degrees from sowing, or the date you set), the parcel's page and a notification ask once; Not yet asks again in 7 days. Yes records the harvest and the subparcel is ready for a new crop.",
				"Când cultura ar trebui să fie coaptă (gradele-zile de la semănat sau data pusă de tine), pagina parcelei și o notificare întreabă o dată; Încă nu întreabă din nou peste 7 zile. Da notează recolta, iar subparcela e gata pentru o nouă cultură.");
		if (icon.equals("note") && title.startsWith(Tr.t("Export", "Exportă"))) return Tr.t("PDF · CSV saves the summary, the next 72 hours and the days in Downloads; the PDF also has the treatment register.", "PDF · CSV salvează rezumatul, următoarele 72 de ore și zilele în Descărcări; PDF-ul are și registrul de tratamente.") + " " + Tr.t("Export all (CSV, ZIP) saves all of the parcel's data in one archive: the log, the treatments, the irrigation, the weather days, the harvests and the seasons, as tables for Excel.", "Export tot (CSV, ZIP) salvează toate datele parcelei într-o arhivă: jurnalul, tratamentele, irigările, vremea pe zile, recoltele și sezoanele, ca tabele pentru Excel.");
		if (icon.equals("note") && title.startsWith(Tr.t("Trial log", "Jurnal de probă"))) return Tr.t("The Trial log, opened from the example parcels screen, records only what Fermier 3.0 does. Save it on the phone and send it for analysis.",
				"Jurnalul de probă, deschis din ecranul parcelelor de exemplu, notează doar ce face Fermier 3.0. Îl salvezi în telefon și îl trimiți pentru analiză.");
		if (icon.equals("map")) return null;
		return Tr.t("In Statistics, under RECORD, you add Irrigation, Measurement, Treatment and Note, each with its date. They feed the water balance and the pre-harvest interval.",
				"În Statistici, sub ÎNREGISTREAZĂ, adaugi Irigare, Măsurătoare, Tratament și Notă, fiecare cu data ei. Ele intră în bilanțul apei și în timpul de pauză.") + "\n\n" + Tr.t("At the top, on every tab: choose the parcel and what you note (spraying, sowing, harvest, irrigation, measurement, note). Right after saving, Undo takes it back.",
					"Sus, pe toate filele: alegi parcela și ce notezi (stropit, semănat, recoltat, irigare, măsurătoare, notă). Imediat după salvare, Anulează îl ia înapoi.");
	}

	static void show(Activity a, boolean dark, String title, String text) {
		AlertDialog.Builder b = new AlertDialog.Builder(a, dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
		b.setTitle(title);
		b.setMessage(text);
		b.setPositiveButton(Tr.t("Close", "Închide"), null);
		Dlg.show(b);
	}
}
