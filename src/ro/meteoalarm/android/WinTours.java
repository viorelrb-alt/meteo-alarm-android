package ro.meteoalarm.android;

import java.util.ArrayList;
import java.util.List;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.030.06 (Viorel 30.12): the (?) of a window walks through its zones (one step = one zone = one idea). The zones are marked
 * with Tour.mark in the window's code; a step whose zone is not on the screen now is left out (UiKit.Sheet.tour). The words are
 * written to stand alone, with no "above/below": the card moves.
 */
final class WinTours {
	private WinTours() {
	}

	private static void add(List<Tour.Step> l, String title, String text, String mark) {
		l.add(new Tour.Step(title, "", text, mark, 0));
	}

	private static void save(List<Tour.Step> l, String en, String ro) {
		add(l, Tr.t("Save", "Salvează"), Tr.t(en, ro), "save");
	}

	static List<Tour.Step> irrigation() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The same as last time", "La fel ca data trecută"), Tr.t("Repeats your last irrigation with one tap and saves it.", "Repetă ultima ta irigare dintr-o atingere și o salvează."), "same");
		add(l, Tr.t("Date", "Data"), Tr.t("The day you watered. It is today unless you change it.", "Ziua în care ai udat. Implicit e azi, dacă n-o schimbi."), "date");
		add(l, Tr.t("Amount", "Cantitatea"), Tr.t("How much you gave, in mm or m³. 1 mm on a hectare is 10 m³ of water. For m³ the app needs the parcel's area.",
				"Cât ai dat, în mm sau în m³. 1 mm pe un hectar înseamnă 10 m³ de apă. Pentru m³ aplicația are nevoie de suprafața parcelei."), "amount");
		add(l, Tr.t("Note (optional)", "Nota (poți sări)"), Tr.t("How you watered, for example “drip, 6 hours”.", "Cum ai udat, de pildă „picurare, 6 ore”."), "note");
		save(l, "The irrigation goes into the history and into the water balance.", "Irigarea intră în istoric și în bilanțul apei.");
		return l;
	}

	static List<Tour.Step> measurement() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date", "Data"), Tr.t("The day you measured.", "Ziua în care ai măsurat."), "date");
		add(l, Tr.t("Rain", "Ploaia"), Tr.t("What your own rain gauge showed, in mm.", "Ce a arătat pluviometrul tău, în mm."), "m_rain");
		add(l, Tr.t("Soil moisture", "Umiditatea solului"), Tr.t("The percent read with your own device.", "Procentul citit cu aparatul tău."), "m_soil");
		add(l, Tr.t("Temperatures", "Temperaturile"), Tr.t("The low and the high of the day, in °C.", "Minima și maxima zilei, în °C."), "m_temp");
		add(l, Tr.t("You saw", "Ai văzut"), Tr.t("Tap what you noticed: frost, hail, glaze ice or standing water.", "Atinge ce ai observat: brumă, grindină, polei sau băltire."), "m_seen");
		add(l, Tr.t("The estimate for today", "Estimarea pentru azi"), Tr.t("The rain and the low the app estimated for that day, to compare with what you measured.",
				"Ploaia și minima estimate de aplicație pentru ziua aceea, ca să le compari cu ce ai măsurat."), "m_est");
		save(l, "At least one value is needed. Yours replace the estimate of that day in the statistics.", "Trebuie cel puțin o valoare. Ale tale înlocuiesc estimarea zilei în statistici.");
		return l;
	}

	static List<Tour.Step> treatment() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date and time", "Data și ora"), Tr.t("When you sprayed. It is now unless you change it.", "Când ai stropit. Implicit e acum."), "date");
		add(l, Tr.t("Product", "Produsul"), Tr.t("The name on the bottle or the bag. Products used before show under “Used:” and you pick them with a tap.",
				"Numele de pe sticlă sau pungă. Produsele folosite înainte apar sub „Folosite:” și le alegi dintr-o atingere."), "tr_product");
		add(l, Tr.t("Active substance", "Substanța activă"), Tr.t("It is on the label. It helps keep the record of treatments.", "O găsești pe etichetă. Ajută la evidența tratamentelor."), "tr_active");
		add(l, Tr.t("Type", "Tipul"), Tr.t("Fungicide, insecticide, herbicide or foliar.", "Fungicid, insecticid, erbicid sau foliar."), "tr_type");
		add(l, Tr.t("Dose", "Doza"), Tr.t("Write the amount and pick the unit: l/ha or kg/ha.", "Scrie cantitatea și alege unitatea: l/ha sau kg/ha."), "tr_dose");
		add(l, Tr.t("Pre-harvest interval", "Timpul de pauză"), Tr.t("The days that must pass between spraying and harvest, from 0 to 365. The app remembers it and warns you.",
				"Zilele care trebuie să treacă între stropit și recoltare, de la 0 la 365. Aplicația îl ține minte și te avertizează."), "tr_phi");
		add(l, Tr.t("The weather", "Cum a fost vremea"), Tr.t("Says whether it was a good time to spray: the wind and whether it rained within 12 hours.", "Spune dacă a fost vreme bună de stropit: vântul și dacă a plouat în 12 ore."), "tr_verdict");
		save(l, "The treatment goes into the history and into the record of treatments.", "Tratamentul intră în istoric și în registrul de tratamente.");
		return l;
	}

	static List<Tour.Step> note() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date", "Data"), Tr.t("The day of the note.", "Ziua notei."), "date");
		add(l, Tr.t("What you write", "Ce scrii"), Tr.t("Anything you saw or did that fits no other form.", "Orice ai văzut sau ai făcut și nu intră în alt formular."), "note");
		save(l, "Without text there is nothing to save.", "Fără text nu se salvează.");
		return l;
	}

	static List<Tour.Step> phase() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Estimated phase", "Faza estimată"), Tr.t("The app estimates the phase from the days since sowing. Here you see what it thinks.", "Aplicația estimează faza după zilele trecute de la semănat. Aici vezi ce crede ea."), "ph_est");
		add(l, Tr.t("Another phase?", "Altă fază?"), Tr.t("If you see something else in the field, pick the phase you saw.", "Dacă în câmp vezi altceva, alegi faza văzută de tine."), "ph_seen");
		add(l, Tr.t("Date seen", "Data observării"), Tr.t("The day you saw it.", "Ziua în care ai văzut-o."), "date");
		save(l, "The phase you saw shows with a blue dot; the next estimates start from it.", "Faza văzută apare cu un punct albastru; estimările următoare pornesc de la ea.");
		return l;
	}

	static List<Tour.Step> harvest() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Harvest date", "Data recoltării"), Tr.t("The day you harvested.", "Ziua recoltării."), "date");
		add(l, Tr.t("Yield (optional)", "Producția (poți sări)"), Tr.t("In t/ha or the total, as you write it. It goes into the comparison of seasons.", "În t/ha sau totalul, cum scrii tu. Intră în compararea sezoanelor."), "hv_yield");
		add(l, Tr.t("Moisture and losses", "Umiditatea și pierderile"), Tr.t("The grain moisture in % and the losses in kg/ha. Both optional.", "Umiditatea boabelor în % și pierderile în kg/ha. Le poți sări."), "hv_moist");
		add(l, Tr.t("Note (optional)", "Nota (poți sări)"), Tr.t("For example “crop lodged at the edge”.", "De pildă „lan culcat pe margine”."), "note");
		save(l, "The crop goes into the parcel's history and the field rests until the next crop.", "Cultura intră în istoricul parcelei, iar terenul se odihnește până la următoarea.");
		return l;
	}

	static List<Tour.Step> lost() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date of the loss", "Data pierderii"), Tr.t("The day you lost the crop.", "Ziua în care ai pierdut cultura."), "date");
		add(l, Tr.t("The reason", "Motivul"), Tr.t("Pick it from the list. It is required.", "Alegi din listă. Este obligatoriu."), "lost_why");
		add(l, Tr.t("How much was lost", "Cât s-a pierdut"), Tr.t("“All” or “Part”. For a part you write the percent (1–100) and the area.", "„Tot” sau „O parte”. La o parte scrii procentul (1–100) și suprafața."), "lost_how");
		add(l, Tr.t("Note (optional)", "Nota (poți sări)"), Tr.t("A few words about what happened.", "Câteva cuvinte despre ce s-a întâmplat."), "note");
		save(l, "The loss goes into the parcel's history.", "Pierderea intră în istoricul parcelei.");
		return l;
	}

	static List<Tour.Step> editRecord() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date", "Data"), Tr.t("Change the day of the record.", "Schimbi ziua înregistrării."), "date");
		save(l, "The record keeps its values and takes the new date.", "Înregistrarea își păstrează valorile și primește data nouă.");
		return l;
	}

	static List<Tour.Step> history() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Seasons ›", "Sezoane ›"), Tr.t("Opens the list of the parcel's seasons and lets you compare two of them.", "Deschide lista sezoanelor parcelei și compararea lor."), "hi_seasons");
		add(l, Tr.t("The records", "Înregistrările"), Tr.t("All the work on the parcel, the newest first. A tap on a record changes its date or its values, or deletes it.", "Toate lucrările parcelei, cele noi primele. O atingere pe o înregistrare îi schimbă data sau valorile, sau o șterge."), "hi_list");
		add(l, Tr.t("Nothing yet", "Nimic încă"), Tr.t("Irrigations, treatments and notes appear here after you write them.", "Aici apar irigările, tratamentele și notele după ce le scrii."), "hi_empty");
		add(l, Tr.t("Deleted", "Șterse"), Tr.t("What you deleted is kept here for a while. A tap brings a record back.", "Ce ai șters rămâne aici o vreme. O atingere readuce înregistrarea."), "hi_deleted");
		return l;
	}

	static List<Tour.Step> seasons() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Pick two seasons", "Alegi două sezoane"), Tr.t("Tap two seasons to tick them, then press Compare.", "Bifezi două sezoane, apoi apeși Compară."), "se_hint");
		add(l, Tr.t("One box, one season", "O casetă = un sezon"), Tr.t("The crop and the variety, the yield, sowing and harvest with the number of days, the treatments, the irrigation, the rain and the growing degrees (GDD).",
				"Cultura și soiul, producția, semănatul și recoltarea cu numărul de zile, tratamentele, irigarea, ploaia și gradele-zile (GDD)."), "se_card");
		add(l, Tr.t("Compare", "Compară"), Tr.t("It turns on when exactly two seasons are ticked.", "Se activează după ce ai bifat exact două sezoane."), "save");
		add(l, Tr.t("The second harvest", "A doua recoltă"), Tr.t("The comparison appears after the second harvest.", "Compararea apare după a doua recoltă."), "se_empty");
		return l;
	}

	static List<Tour.Step> compare() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The two seasons", "Cele două sezoane"), Tr.t("The two seasons face to face, each with its period and its number of days.", "Cele două sezoane față în față, fiecare cu perioada și numărul de zile."), "cmp-seasons");
		add(l, Tr.t("Yield", "Producția"), Tr.t("The change between the seasons. Green is more, red is less.", "Schimbarea dintre sezoane. Verde înseamnă mai mult, roșu mai puțin."), "cmp-yield");
		add(l, Tr.t("Rain", "Ploaia"), Tr.t("One bar for each season. The longest bar is the rainier season.", "O bară pentru fiecare sezon. Cea mai lungă bară e sezonul mai ploios."), "cmp-rain");
		add(l, Tr.t("Growing degrees (GDD)", "Căldura adunată (GDD)"), Tr.t("How warm the season was for the plant. Same kind of bars.", "Cât de cald a fost sezonul pentru plantă. Același fel de bare."), "cmp-gdd");
		add(l, Tr.t("Irrigation", "Irigarea"), Tr.t("The water you gave. If it is the same in both seasons, one line says so.", "Apa dată. Dacă e la fel în ambele sezoane, o singură linie o spune."), "cmp-irrig");
		add(l, Tr.t("Treatments", "Tratamentele"), Tr.t("How many treatments in each season. The same count shows in one line.", "Câte tratamente în fiecare sezon. Același număr apare într-o singură linie."), "cmp-treat");
		add(l, Tr.t("Days", "Zilele"), Tr.t("The length of each season, from sowing to harvest.", "Durata fiecărui sezon, de la semănat la recoltare."), "cmp-days");
		return l;
	}

	static List<Tour.Step> export() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, "PDF", Tr.t("The summary, the next 72 hours and the days, in Downloads. The PDF also holds the record of treatments.", "Rezumatul, următoarele 72 de ore și zilele, în Descărcări. PDF-ul are și registrul de tratamente."), "ex_pdf");
		add(l, "Excel (CSV)", Tr.t("The same data as a table you can open in Excel.", "Aceleași date ca tabel, pe care îl deschizi în Excel."), "ex_csv");
		add(l, Tr.t("Everything (ZIP)", "Tot (ZIP)"), Tr.t("All the data of the parcel in one archive, as tables for Excel.", "Toate datele parcelei într-o arhivă, ca tabele pentru Excel."), "ex_all");
		return l;
	}

	static List<Tour.Step> chooser() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The parcel", "Parcela"), Tr.t("Pick the parcel you are writing about.", "Alegi parcela pentru care scrii."), "n3_parcel");
		add(l, Tr.t("What you note", "Ce notezi"), Tr.t("Seven kinds: sprayed, sown, harvested, irrigation, measurement, observation, note. A tap opens the right form.", "Șapte feluri: stropit, semănat, recoltat, irigare, măsurătoare, observație, notă. O atingere deschide formularul potrivit."), "n3_kind");
		return l;
	}

	static List<Tour.Step> spray() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The product", "Produsul"), Tr.t("Pick one of the products you used before. The first one is written in the full form.", "Alegi unul din produsele folosite înainte. Primul îl scrii în formularul complet."), "sp_product");
		add(l, Tr.t("The dose", "Doza"), Tr.t("It is needed to save: write the amount and the unit. “As last time” fills it in. It is sprayed now, on the whole parcel.", "Este obligatorie ca să salvezi: scrie cantitatea și unitatea. „Ca data trecută” o completează. Se stropește acum, pe toată parcela."), "sp_dose");
		add(l, Tr.t("Another product", "Alt produs"), Tr.t("Opens the full form: product, active substance, type, date and the pre-harvest interval.", "Deschide formularul complet: produs, substanță activă, tip, dată și timp de pauză."), "sp_more");
		save(l, "You see “Sprayed: noted in the journal” and can undo it at once.", "Vezi „Stropit: notat în jurnal” și poți anula imediat.");
		return l;
	}

	static List<Tour.Step> sow() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The crop", "Cultura"), Tr.t("What you sow, the area and the day (today) are already filled in.", "Ce semeni, suprafața și ziua (azi) sunt deja puse."), "sw_crop");
		add(l, Tr.t("Add details", "Detalii în plus"), Tr.t("Density and rows, and the fertiliser, only if you want to write them.", "Densitatea și rândurile, și îngrășământul, doar dacă vrei să le scrii."), "sw_more");
		add(l, Tr.t("Density and row", "Densitate și rând"), Tr.t("The density and the distance between rows, in cm.", "Densitatea și distanța între rânduri, în cm."), "sw_density");
		add(l, Tr.t("Fertiliser", "Îngrășământ"), Tr.t("What you put and how many kg per hectare.", "Ce ai pus și câte kg pe hectar."), "sw_fert");
		add(l, Tr.t("Another crop or date", "Altă cultură sau dată"), Tr.t("Opens the full form if it is another crop or another day.", "Deschide formularul complet dacă e altă cultură sau altă zi."), "sw_other");
		save(l, "The sowing goes into the journal.", "Semănatul intră în jurnal.");
		return l;
	}

	static List<Tour.Step> observe() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("What you saw", "Ce ai văzut"), Tr.t("Weeds, diseases, pests or plants per m².", "Buruieni, boli, dăunători sau plante pe m²."), "ob_what");
		add(l, Tr.t("Which one and how much", "Care și cât de mult"), Tr.t("The name, if you know it, and a level: little, some or much.", "Numele, dacă îl știi, și o treaptă: puțin, mediu sau mult."), "ob_how");
		add(l, Tr.t("Counting plants", "Numărarea plantelor"), Tr.t("When you counted, and the number of plants per m² (required).", "Când ai numărat și câte plante pe m² (obligatoriu)."), "ob_count");
		add(l, Tr.t("Date", "Data"), Tr.t("The day you saw it.", "Ziua în care ai văzut."), "date");
		add(l, Tr.t("Note (optional)", "Nota (poți sări)"), Tr.t("A few words, if you want.", "Câteva cuvinte, dacă vrei."), "note");
		save(l, "The observation goes into the journal.", "Observația intră în jurnal.");
		return l;
	}
}
