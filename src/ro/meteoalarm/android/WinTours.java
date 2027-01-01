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
		add(l, Tr.t("Minimum temperature", "Temperatura minimă"), Tr.t("The low of the day, in °C.", "Minima zilei, în °C."), "m_tmin");
		add(l, Tr.t("Maximum temperature", "Temperatura maximă"), Tr.t("The high of the day, in °C.", "Maxima zilei, în °C."), "m_tmax");
		add(l, Tr.t("You saw", "Ai văzut"), Tr.t("Tap what you noticed: hoarfrost, hail, glaze ice or pooling.", "Atinge ce ai observat: brumă, grindină, polei sau băltire."), "m_seen");
		add(l, Tr.t("The estimate for today", "Estimarea pentru azi"), Tr.t("The rain and the low the app estimated for that day, to compare with what you measured.",
				"Ploaia și minima estimate de aplicație pentru ziua aceea, ca să le compari cu ce ai măsurat."), "m_est");
		save(l, "At least one value is needed. Yours replace the estimate of that day in the statistics.", "Trebuie cel puțin o valoare. Ale tale înlocuiesc estimarea zilei în statistici.");
		return l;
	}

	static List<Tour.Step> treatment() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date and time", "Data și ora"), Tr.t("When you sprayed. It is now unless you change it.", "Când ai stropit. Implicit e acum."), "date");
		add(l, Tr.t("Product", "Produsul"), Tr.t("The name on the bottle or the bag. Products used before show under “Used before:” and you pick them with a tap.",
				"Numele de pe sticlă sau pungă. Produsele folosite înainte apar sub „Folosite:” și le alegi dintr-o atingere."), "tr_product");
		add(l, Tr.t("Active substance", "Substanța activă"), Tr.t("It is on the label. It helps keep the record of treatments.", "O găsești pe etichetă. Ajută la evidența tratamentelor."), "tr_active");
		add(l, Tr.t("Type", "Tipul"), Tr.t("Fungicide, insecticide, herbicide or foliar.", "Fungicid, insecticid, erbicid sau foliar."), "tr_type");
		add(l, Tr.t("Dose", "Doza"), Tr.t("Write the amount and pick the unit: l/ha or kg/ha.", "Scrie cantitatea și alege unitatea: l/ha sau kg/ha."), "tr_dose");
		add(l, Tr.t("Pre-harvest interval", "Timpul de pauză"), Tr.t("The days that must pass between spraying and harvest, from 0 to 365. The app remembers it and warns you.",
				"Zilele care trebuie să treacă între stropit și recoltare, de la 0 la 365. Aplicația îl ține minte și te avertizează."), "tr_phi");
		add(l, Tr.t("The weather", "Cum a fost vremea"), Tr.t("Says whether it was a good time to spray, from the wind, the ΔT and the rain in the next 12 hours.", "Spune dacă a fost vreme bună de stropit, după vânt, ΔT și ploaia din următoarele 12 ore."), "tr_verdict");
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
		add(l, Tr.t("Estimated phase", "Faza estimată"), Tr.t("The app estimates the phase from the heat accumulated since sowing. Here you see what it thinks.", "Aplicația estimează faza după căldura adunată de la semănat. Aici vezi ce crede ea."), "ph_est");
		add(l, Tr.t("Another phase?", "Altă fază?"), Tr.t("If you see something else in the field, pick the phase you saw.", "Dacă în câmp vezi altceva, alegi faza văzută de tine."), "ph_seen");
		add(l, Tr.t("Date seen", "Data observării"), Tr.t("The day you saw it.", "Ziua în care ai văzut-o."), "date");
		save(l, "The phase you saw shows with a blue dot; the next estimates start from it.", "Faza văzută apare cu un punct albastru; estimările următoare pornesc de la ea.");
		return l;
	}

	static List<Tour.Step> harvest() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Harvest date", "Data recoltării"), Tr.t("The day you harvested.", "Ziua recoltării."), "date");
		add(l, Tr.t("Yield (optional)", "Producția (poți sări)"), Tr.t("You write it in t/ha; the total is worked out by itself. It goes into the comparison of seasons.", "Scrii în t/ha; totalul se calculează singur. Intră în compararea sezoanelor."), "hv_yield");
		add(l, Tr.t("Total", "Total"), Tr.t("The yield times the area of the subparcel. It is only shown, you do not write it.", "Producția înmulțită cu suprafața subparcelei. Doar se arată, nu o scrii."), "hv_total");
		add(l, Tr.t("Moisture and losses", "Umiditatea și pierderile"), Tr.t("The grain moisture in % and the losses in kg/ha. Both optional.", "Umiditatea boabelor în % și pierderile în kg/ha. Le poți sări."), "hv_moist");
		add(l, Tr.t("Note (optional)", "Nota (poți sări)"), Tr.t("For example “crop lodged at the edge”.", "De pildă „lan culcat pe margine”."), "note");
		save(l, "The crop goes into the parcel's history and the field rests until the next crop.", "Cultura intră în istoricul parcelei, iar terenul se odihnește până la următoarea.");
		return l;
	}

	static List<Tour.Step> lost() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date of the loss", "Data pierderii"), Tr.t("The day you lost the crop.", "Ziua în care ai pierdut cultura."), "date");
		add(l, Tr.t("The reason", "Motivul"), Tr.t("Pick it from the list. It is required.", "Alegi din listă. Este obligatoriu."), "lost_why");
		add(l, Tr.t("How much was lost", "Cât s-a pierdut"), Tr.t("“All” or “A part”. For a part you write the percent lost (1–100); the area affected is worked out.", "„Tot” sau „O parte”. La o parte scrii procentul pierdut (1–100); suprafața afectată se calculează singură."), "lost_how");
		add(l, Tr.t("Note (optional)", "Nota (poți sări)"), Tr.t("A few words about what happened.", "Câteva cuvinte despre ce s-a întâmplat."), "note");
		save(l, "The loss goes into the parcel's history.", "Pierderea intră în istoricul parcelei.");
		return l;
	}

	static List<Tour.Step> editRecord() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date", "Data"), Tr.t("Change the day of the record.", "Schimbi ziua înregistrării."), "date");
		add(l, Tr.t("Delete", "Șterge"), Tr.t("Puts the record in “Deleted” in the history, where a tap brings it back.", "Pune înregistrarea la „Șterse” din istoric, de unde o readuci cu o atingere."), "del");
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
		add(l, Tr.t("The product", "Produsul"), Tr.t("Up to three products you used before: tap one. The first time, you write the product in the full form.", "Cel mult trei produse folosite înainte: atingi unul. Prima dată, produsul îl scrii în formularul complet."), "sp_product");
		add(l, Tr.t("The dose", "Doza"), Tr.t("If you used the product before, last time's dose is already filled in. Otherwise you write the amount and the unit. It is required to save. It is sprayed now, on the whole parcel.", "Dacă ai mai folosit produsul, doza de data trecută este deja pusă. Altfel, scrii cantitatea și unitatea. E obligatorie ca să salvezi. Se stropește acum, pe toată parcela."), "sp_dose");
		add(l, Tr.t("Another product", "Alt produs"), Tr.t("Opens the full form: product, active substance, type, date and the pre-harvest interval.", "Deschide formularul complet: produs, substanță activă, tip, dată și timp de pauză."), "sp_more");
		save(l, "You see “Sprayed: noted in the journal” and can undo it at once.", "Vezi „Stropit: notat în jurnal” și poți anula imediat.");
		return l;
	}

	static List<Tour.Step> sow() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The crop", "Cultura"), Tr.t("What you sow. The area and the day (today) are already filled in.", "Ce semeni. Suprafața și ziua (azi) sunt deja puse."), "sw_crop");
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
		add(l, Tr.t("Which one and how much", "Care și cât de mult"), Tr.t("The name, if you know it, and a level: little, medium or a lot.", "Numele, dacă îl știi, și o treaptă: puțin, mediu sau mult."), "ob_how");
		add(l, Tr.t("Counting plants", "Numărarea plantelor"), Tr.t("When you counted, and the number of plants per m² (required).", "Când ai numărat și câte plante pe m² (obligatoriu)."), "ob_count");
		add(l, Tr.t("Date", "Data"), Tr.t("The day you saw it.", "Ziua în care ai văzut."), "date");
		add(l, Tr.t("Note (optional)", "Nota (poți sări)"), Tr.t("A few words, if you want.", "Câteva cuvinte, dacă vrei."), "note");
		save(l, "The observation goes into the journal.", "Observația intră în jurnal.");
		return l;
	}

	/** v3.040: the samples of a field count. */
	static List<Tour.Step> samples() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The subparcel", "Subparcela"), Tr.t("Each subparcel has its own samples and its own estimate.", "Fiecare subparcelă are probele ei și estimarea ei."), "ct_sub");
		add(l, Tr.t("What you count", "Ce numeri"), Tr.t("For a crop with a name written by you, you choose what is counted. It can be changed until the first sample.", "La o cultură cu nume scris de tine, alegi ce se numără. Se poate schimba până la prima probă."), "ct_unit");
		add(l, Tr.t("The estimate", "Estimarea"), Tr.t("From 5 samples on, the app shows their average in t/ha and in tonnes. The dots are the samples, the line is the average. Samples only from the good places give too high an estimate.",
				"De la 5 probe în sus, aplicația arată media lor, în t/ha și în tone. Punctele sunt probele, linia este media. Probele luate doar din locurile bune dau o estimare prea mare."), "ct_result");
		add(l, Tr.t("Samples", "Probe"), Tr.t("Each sample is saved at once, without internet. Tap one to correct or delete it; the button with “+” adds the next one.", "Fiecare probă se salvează imediat, fără internet. O atingi ca s-o corectezi sau s-o ștergi; butonul cu „+” adaugă următoarea."), "ct_list");
		add(l, Tr.t("The mass of 1000 grains", "Masa a 1000 de boabe"), Tr.t("“Estimated” is a guide value for the crop. Weigh 1000 grains and write their mass for a better estimate.", "„Estimat” este o valoare orientativă pentru cultură. Cântărește 1000 de boabe și scrie masa lor, pentru o estimare mai bună."), "ct_mass");
		add(l, Tr.t("Losses, kg/ha (optional)", "Pierderi, kg/ha (opțional)"), Tr.t("What stays in the field at the harvest. It is taken off the estimate.", "Ce rămâne în câmp la recoltare. Se scade din estimare."), "ct_loss");
		add(l, Tr.t("Moisture (optional)", "Umiditatea (poți sări)"), Tr.t("The moisture of the grains you weighed. With it, the yield is worked out at the standard moisture and can be compared with the harvest.", "Umiditatea boabelor cântărite de tine. Cu ea, producția se calculează la umiditatea standard și se poate compara cu recolta."), "ct_moist");
		return l;
	}

	/** v3.040: one sample of a field count. */
	static List<Tour.Step> sample() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Between rows", "Între rânduri"), Tr.t("The space between rows, in cm. It comes from the sowing; if you did not write it there, you write it here once.", "Distanța dintre rânduri, în cm. Vine de la semănat; dacă nu ai scris-o acolo, o scrii aici o singură dată."), "cs_row");
		add(l, Tr.t("What you counted", "Ce ai numărat"), Tr.t("Measure a length of row, count along it and write both numbers.", "Măsori o lungime de rând, numeri pe ea și scrii cele două numere."), "cs_count");
		add(l, Tr.t("The grains", "Boabele"), Tr.t("Count the grains on a few plants and write the average.", "Numeri boabele la câteva plante și scrii media."), "cs_grains");
		add(l, Tr.t("Per m²", "Pe m²"), Tr.t("The app works it out from the length of row and the space between rows.", "Aplicația îl calculează din lungimea rândului și distanța dintre rânduri."), "cs_per");
		add(l, Tr.t("Delete the sample", "Șterge proba"), Tr.t("Takes the sample out. “Undo” brings it back right after.", "Scoate proba. „Anulează” o aduce înapoi imediat după."), "cs_del");
		save(l, "The sample is saved and you go back to the list.", "Proba se salvează și te întorci la listă.");
		return l;
	}

	static List<Tour.Step> backup() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The last copy", "Ultima copie"), Tr.t("How many parcels you have and when the last copy was made. “No copy yet” means you made none.", "Câte parcele ai și când s-a făcut ultima copie. „Nicio copie încă” înseamnă că n-ai făcut niciuna."), "bk_last");
		add(l, Tr.t("Data selection", "Selecție date"), Tr.t("All the parcels or only some of them.", "Toate parcelele sau doar unele dintre ele."), "bk_what");
		add(l, Tr.t("Save a copy", "Salvează o copie"), Tr.t("A copy on this phone. The next time the window opens where you saved it.", "O copie pe telefon. Data viitoare fereastra se deschide unde ai salvat-o."), "bk_save");
		add(l, Tr.t("Google Drive", "Google Drive"), Tr.t("Opens the Google Drive app: choose or make the folder, then tap Save.", "Deschide aplicația Google Drive: alegi sau faci folderul, apoi atingi Salvează."), "bk_drive");
		add(l, Tr.t("Send a copy", "Trimite o copie"), Tr.t("Sends the copy to someone, by the apps of your phone.", "Trimite copia cuiva, prin aplicațiile telefonului."), "bk_send");
		add(l, Tr.t("Automatic copy", "Copie automată"), Tr.t("Off, every 14 days, monthly or every 2 months. The app keeps the last 4 inside itself; they are lost if you remove the app. The trial parcels are not in them.",
				"Oprită, la 14 zile, lunar sau la 2 luni. Aplicația păstrează ultimele 4 în ea; se pierd dacă ștergi aplicația. Parcelele de probă nu intră."), "bk_auto");
		add(l, Tr.t("Import", "Import"), Tr.t("Brings back a copy. You choose: Add keeps what you have, Replace makes it as in the copy.", "Aduce înapoi o copie. Alegi: „Adaugă” păstrează ce ai, „Înlocuiește” face ca în copie."), "bk_import");
		add(l, Tr.t("Towns and settings", "Localități și setări"), Tr.t("The other export: your towns, favourites and settings too.", "Celălalt export: și localitățile, favoritele și setările."), "bk_all");
		return l;
	}

	static List<Tour.Step> whichParcels() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Choose the parcels", "Alegi parcelele"), Tr.t("Tick what goes into the copy.", "Bifezi ce intră în copie."), "wp_list");
		add(l, Tr.t("Done", "Gata"), Tr.t("Your choice shows on the “Data selection” button.", "Alegerea se vede pe butonul „Selecție date”."), "wp_ok");
		return l;
	}

	static List<Tour.Step> importCopy() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Automatic copies", "Copii automate"), Tr.t("The ones the app made by itself.", "Cele făcute de aplicație singură."), "im_auto");
		add(l, Tr.t("Your copies", "Copiile tale"), Tr.t("The ones you saved, in the folder you chose, with the date. Tap one to import it.", "Cele salvate de tine, din folderul ales, cu data. Atingi una ca s-o imporți."), "im_mine");
		add(l, Tr.t("From elsewhere", "Din altă parte"), Tr.t("“Choose a file” opens where you saved the last copy.", "„Alege un fișier” se deschide unde ai salvat ultima copie.") + " " + Tr.t("For Google Drive, tap the menu in that window.", "Pentru Google Drive, atinge meniul din fereastra aceea."), "im_file");
		return l;
	}

	static List<Tour.Step> parcelData() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Terrain ›", "Terenul ›"), Tr.t("The slope and the lower places, from the relief of the area; it works without internet. Opens the Terrain window.", "Panta și locurile mai joase, din relieful zonei; merge fără internet. Deschide fereastra Terenul."), "pd_terrain");
		add(l, Tr.t("Soil", "Solul"), Tr.t("The type, the texture and the depth: you write them (the soil map is not in the app).", "Tipul, textura și adâncimea: le scrii tu (harta de sol nu e în aplicație)."), "pd_soil");
		add(l, Tr.t("Water", "Apa"), Tr.t("Whether water stands on the parcel and whether you irrigate.", "Dacă băltește apa pe parcelă și dacă irigi."), "pd_water");
		add(l, Tr.t("Soil analysis (optional)", "Analiza de sol (poți sări)"), Tr.t("Humus, phosphorus and potassium, only what your analysis says. Nothing is required.", "Humus, fosfor, potasiu, doar ce spune analiza ta. Nimic nu e obligatoriu."), "pd_lab");
		add(l, Tr.t("Yield in a good year", "Producția într-un an bun"), Tr.t("t/ha for the crop on the parcel. It helps estimate the harvest.", "t/ha pentru cultura de pe parcelă. Ajută la estimarea recoltei."), "pd_yield");
		add(l, Tr.t("Crops of past years", "Culturile din anii trecuți"), Tr.t("The year, the crop and the yield; “Add a year” puts one more.", "Anul, cultura, producția; „+ Adaugă un an” mai pune una."), "pd_past");
		save(l, "Nothing is required: it saves what you wrote.", "Nimic nu e obligatoriu: se salvează ce ai scris.");
		return l;
	}

	static List<Tour.Step> lowPlace() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("What it shows", "Ce arată"), Tr.t("The area of the lower place, its slope and where it falls, and the note that water may stand there, estimated from the relief.", "Suprafața locului jos, panta și spre unde coboară, și nota că acolo poate bălti apa, estimate din relief."), "lj_info");
		add(l, Tr.t("Stands here / does not", "Băltește / nu băltește"), Tr.t("You say it. It is saved in the parcel data.", "Spui tu. Se salvează în datele parcelei."), "lj_choice");
		return l;
	}

	static List<Tour.Step> trialDay() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The trial day", "Ziua de probă"), Tr.t("The day the example parcels “live” in. Tap to change it.", "Ziua în care „trăiesc” parcelele de exemplu. O schimbi dintr-o atingere."), "dp_day");
		add(l, Tr.t("Ready-made days", "Gata făcute"), Tr.t("Autumn sowing, spring or harvest: the next such day.", "Semănat de toamnă, primăvară sau recoltare: următoarea zi de felul acesta."), "dp_presets");
		save(l, "The examples start as if it were that day.", "Exemplele pornesc ca și cum ar fi ziua aceea.");
		return l;
	}

	static List<Tour.Step> trialLog() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("What is written", "Ce se scrie"), Tr.t("Only what Fermier 3.0 does with the examples.", "Doar ce face Fermier 3.0 cu exemplele."), "jp_text");
		add(l, Tr.t("Save", "Salvează"), Tr.t("Saves the log on the phone, to send and read.", "Salvează jurnalul în telefon, ca să-l trimiți și să fie citit."), "jp_save");
		add(l, Tr.t("Delete the log", "Șterge jurnalul"), Tr.t("Empties the trial log.", "Golește jurnalul de probă."), "jp_delete");
		return l;
	}

	static List<Tour.Step> settings() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Towns and parcels", "Locații și parcele"), Tr.t("Your towns and favourites, the lists of towns and the parcels with their copies.", "Localitățile și favoritele tale, listele de localități și parcelele, cu copiile lor."), "st_towns");
		add(l, Tr.t("Alerts & behaviour", "Alerte și comportament"), Tr.t("Notifications, the update mode, the widgets and the other things the app does by itself.", "Notificările, modul de actualizare, widget-urile și ce mai face aplicația singură."), "st_alerts");
		add(l, Tr.t("Preferences & display", "Preferințe și afișaj"), Tr.t("Temperature unit, the clock, the language, the theme and the icons.", "Unitatea de temperatură, ceasul, limba, tema și iconurile."), "st_prefs");
		add(l, "Fermier 3.0", Tr.t("Shows while the examples are on: the example parcels and the trial day.", "Apare cât timp exemplele sunt pornite: parcelele de exemplu și ziua de probă."), "st_f3");
		add(l, Tr.t("Hidden mode", "Mod ascuns"), Tr.t("Shown only while the test mode (USA) is on. Off: the app goes back to Europe and this card goes away.", "Apare doar cât timp modul de test (SUA) e pornit. Oprit: aplicația revine la Europa, iar cardul dispare."), "st_hidden");
		add(l, Tr.t("System & support", "Sistem și suport"), Tr.t("Farmer mode, permissions, the log, the update, sharing the app, the Help and About.", "Modul fermier, permisiunile, jurnalul, actualizarea, partajarea aplicației, Ajutorul și Despre."), "st_system");
		return l;
	}

	static List<Tour.Step> lists() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Check now", "Verifică acum"), Tr.t("Reads the lists on GitHub at once and tells you what changed.", "Citește acum listele de pe GitHub și spune ce s-a schimbat."), "ls_check");
		add(l, Tr.t("Add a country", "Adaugă o țară"), Tr.t("Downloads a country's list before a trip, so you have it without internet.", "Descarcă lista unei țări înainte de drum, ca s-o ai și fără internet."), "ls_add");
		add(l, Tr.t("On the phone", "În telefon"), Tr.t("The countries whose lists are on the phone, with the size. The bin deletes a list; your own towns stay.", "Țările ale căror liste sunt în telefon, cu mărimea. Coșul șterge lista; localitățile tale rămân."), "ls_countries");
		add(l, Tr.t("Automatic download", "Descărcare automată"), Tr.t("The switch stops the download of lists on arrival in another country. A list is deleted after 60 days without use.", "Comutatorul oprește descărcarea listelor la sosirea în altă țară. O listă se șterge după 60 de zile fără folosire."), "ls_auto");
		return l;
	}

	static List<Tour.Step> log() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Size and errors", "Mărimea și erorile"), Tr.t("What the app did in the last 30 days, with its size. Errors stay longer.", "Ce a făcut aplicația în ultimele 30 de zile, cu mărimea. Erorile rămân mai mult."), "lg_size");
		add(l, Tr.t("The log", "Jurnalul"), Tr.t("The lines, newest first. A long tap selects text, which you can copy.", "Liniile, cele noi primele. Atingerea lungă selectează textul, ca să-l poți copia."), "lg_see");
		add(l, Tr.t("Send and Save", "Trimite și Salvează"), Tr.t("Send the log to someone or save it on the phone. Save opens where you saved last time.", "Trimite jurnalul cuiva sau salvează-l în telefon. Salvează se deschide unde ai salvat data trecută."), "lg_share");
		return l;
	}

	static List<Tour.Step> splitShare() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The share", "Procentul"), Tr.t("The part of the parcel this piece takes. Empty: it is worked out from the lines.", "Cât din parcelă ia această bucată. Gol: se calculează din linii."), "sh_pct");
		save(l, "The share is kept and the page is drawn again.", "Procentul se păstrează, iar pagina se desenează din nou.");
		return l;
	}

	static List<Tour.Step> splitPoint() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Latitude", "Latitudine"), Tr.t("The north-south position of the point.", "Poziția nord-sud a punctului."), "pt_lat");
		add(l, Tr.t("Longitude", "Longitudine"), Tr.t("The east-west position. The point is put on the edge of the parcel, nearest to these coordinates.", "Poziția est-vest. Punctul se pune pe marginea parcelei, cel mai aproape de aceste coordonate."), "pt_lon");
		save(l, "The point moves and the lines are drawn again.", "Punctul se mută, iar liniile se desenează din nou.");
		return l;
	}

	static List<Tour.Step> splitParts() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The number of parts", "Numărul de părți"), Tr.t("From 2 up to the maximum shown.", "De la 2 până la maximul arătat."), "sp_n");
		save(l, "The parcel is split in that many equal parts, which you can move.", "Parcela se împarte în atâtea părți egale, pe care le poți muta.");
		return l;
	}

	static List<Tour.Step> splitCrop() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The crop of the part", "Cultura părții"), Tr.t("Tap the crop. “None” (for the next crop) leaves the part free.", "Atingi cultura. „Niciuna” (la cultura următoare) lasă partea liberă."), "pn_crop");
		return l;
	}

	static List<Tour.Step> quakes() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Update the list", "Actualizează lista"), Tr.t("The round arrow downloads the list again. Under it you see when it was last updated.", "Săgeata rotundă descarcă lista din nou. Sub ea vezi când a fost actualizată ultima dată."), "hp_refresh");
		add(l, Tr.t("The earthquakes", "Cutremurele"), Tr.t("The recent earthquakes: first the last 7 days in the country of the town shown, then the last 48 hours in Europe and Turkey.", "Cutremurele recente: întâi ultimele 7 zile din țara localității afișate, apoi ultimele 48 de ore din Europa și Turcia."), "hp_list");
		return l;
	}

	static List<Tour.Step> updateMode() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("What it changes", "Ce schimbă"), Tr.t("Updating from the app needs the permission to install apps. Play Protect warns about it.", "Actualizarea din aplicație cere permisiunea de a instala aplicații. Play Protect avertizează în legătură cu ea."), "bs_text");
		add(l, Tr.t("Turn it on", "Pornește"), Tr.t("Turns the mode on. Cancel leaves the update in the browser.", "Pornește modul. Anulează lasă actualizarea din browser."), "bs_ok");
		return l;
	}

	static List<Tour.Step> sources() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The sources", "Sursele"), Tr.t("The data, maps, icons, font and methods the app uses, with their licences.", "Datele, hărțile, iconurile, fontul și metodele folosite de aplicație, cu licențele lor."), "bs_text");
		return l;
	}

	static List<Tour.Step> bin() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The deleted parcels", "Parcelele șterse"), Tr.t("They stay here 15 days, with the date they were deleted. After that they are gone for good.", "Rămân aici 15 zile, cu data ștergerii. După aceea dispar definitiv."), "bin_list");
		return l;
	}
}
