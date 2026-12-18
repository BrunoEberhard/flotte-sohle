/**
 * Übersicht über die Veranstalter-Provider (Stand 18.12.2026, ohne Package {@code inactive}).
 *
 * <h2>Vorgehen dieser Prüfung</h2>
 * <ul>
 * <li>Code gelesen: Strategie jedes Providers (Crawler, Consumer, Rule oder Import) und Registrierung in
 * {@code DanceEventProviders}.</li>
 * <li>Webseiten abgerufen und die im Code verwendeten Selektoren bzw. Endpunkte gegen den Live-Inhalt geprüft
 * (jsoup 1.16.1). Bei Rules nur Stichprobe auf der Startseite: Wochentag, Zeit, Preis.</li>
 * <li>Nicht geprüft: Detaildaten einzelner Anlässe, Seiten die per JavaScript laden, Seiten mit Bot-Schutz.</li>
 * </ul>
 *
 * <h2>Die vier Strategien</h2>
 * <ul>
 * <li><b>Crawler</b> ({@code *Crawler}): lädt die Agenda-Seite des Veranstalters und parst das HTML mit Jsoup. Bricht,
 * sobald sich das Markup ändert. Ist meist die fragilste Variante.</li>
 * <li><b>Consumer</b> ({@code *Consumer}): liest einen strukturierten Feed (iCal, JSON, XML). Am stabilsten, sofern
 * der Feed noch existiert.</li>
 * <li><b>Rule</b> ({@code *Rule}): erzeugt Termine im Code nach Wochentag oder Monatsmuster (z.B. «jeden Samstag»)
 * und liest die Website nicht. Termine stimmen nur, solange die Regel noch dem Veranstalter entspricht. Der Code
 * merkt davon nichts.</li>
 * <li><b>Import</b> ({@code *Import}, {@code TanzTreffLocations}): ist ein {@code LocationProvider}, kein
 * {@code DanceEventProvider}. Er liest beim Start nur die CSV aus {@code resources/data} und nur Termine in der
 * Zukunft. Er läuft nicht über den Scheduler (der iteriert nur über {@code DanceEventProvider}). Ein Import liefert
 * also nie neue Termine. Alle CSV-Dateien enthalten nur Termine bis höchstens 2024.</li>
 * </ul>
 *
 * <h2>Befund</h2>
 * Von den aktiven Providern funktioniert ein Teil. Viele sind kaputt oder veraltet, und die Imports sind
 * grundsätzlich tot. Die wichtigsten Punkte:
 * <ul>
 * <li>Keine Termine mehr: {@code TanzbarZofingenRule} (fest auf Datum 15.12.2025 begrenzt, erzeugt daher nichts mehr; ersetzt durch {@code TanzbarZofingenCrawler};
 * die Website listet Termine ab 22.12.2026).</li>
 * <li>Falsches Muster: {@code UtopiaRule} erzeugt Montage, die Website hat den Anlass am Freitag 18.12.2026.</li>
 * <li>Crawler ohne Ergebnis wegen geändertem Markup: {@code DanceInnCrawler}, {@code ChesselhuusCrawler},
 * {@code TanzwerkShCrawler} (nicht aktiv), {@code DanceoramaCrawler} (nicht aktiv), {@code HappyAndMadCrawler} (Datumsliste
 * fehlt).</li>
 * <li>Quelle nicht mehr vorhanden: {@code BlueboxConsumer} (Endpunkt liefert leere Antwort),
 * {@code RyvaCrawler} (Wix-API 404), {@code DancePassionCrawler} (Tabelle wird per JavaScript geladen).</li>
 * <li>Seite nicht mehr erreichbar oder Anlass gelöscht: {@code BadenerTanzCenterCrawler}, {@code Time2DanceCrawler},
 * {@code DanceVisionCrawler} (nicht registriert), {@code BallroomDancingImport}, {@code TanzPunktRynachImport}.</li>
 * <li>Abweichende Zeiten oder Preise: {@code Meet2DanceRule} (Samstag 20:00 statt 20:30, CHF 20 statt 10),
 * {@code ZinneSargansRule} (Wochentage und Zeiten stimmen nicht), {@code TanzbarBinningenRule} (Website: 1. und 3.
 * Sonntag, Code: Samstage), {@code HasenstrickRule} (Donnerstag auf der Website nicht zu finden, Regel gilt nur
 * April bis September).</li>
 * <li>Veraltete Ausnahme im Code: {@code SchuetzenhausRule} (Website: keine Stubeten mehr), {@code DancersRule}
 * (Osterdatum 2019 fest verdrahtet).</li>
 * </ul>
 *
 * <h2>Status pro Provider</h2>
 * Legende: <b>OK</b> Selektor/Quelle und Inhalt stimmen. <b>Prüfen</b> Teilweise bestätigt oder unklar.
 * <b>Kaputt</b> Quelle oder Parser liefert nichts Brauchbares. <b>Tot</b> Seite existiert nicht mehr oder wurde
 * aufgegeben.
 *
 * <h3>Crawler und Consumer (registriert, aktiv)</h3>
 * <ul>
 * <li>{@code AureaCrawler}: OK. Eventfrog-Liste, Selektoren treffen 38 Kacheln, davon 6 Paartanz.</li>
 * <li>{@code BlueboxConsumer}: Kaputt. JSON-Endpunkt von blue-box.ch liefert eine leere Antwort. Neue Quelle suchen
 * oder deaktivieren.</li>
 * <li>{@code ChesselhuusCrawler}: Kaputt. {@code ul.ee-list-events} existiert nicht mehr, der Code bricht mit
 * NullPointerException ab. Keine Paar-Tanz-Einträge gefunden.</li>
 * <li>{@code DanceInnCrawler}: Kaputt. Klasse {@code event} kommt nicht mehr vor, 0 Treffer.</li>
 * <li>{@code DanceLoungeCrawler}: Prüfen. Die Liste enthält 20 Termine, der Selektor {@code
 * .tribe-events-calendar-list__event-row} trifft aber nur 1 Element. Vermutlich wird nur ein Termin pro Lauf
 * übernommen. Parser am Markup prüfen.</li>
 * <li>{@code MarinaLachenCrawler} (erbt von {@code DanceLoungeCrawler}, Filter auf «marina»): Kaputt. Die Liste
 * enthält keine Marina-Termine mehr, marinalachen.ch hat keine Eventliste.</li>
 * <li>{@code PrimaLocationCrawler}: Prüfen. Titelselektor trifft 2 «Tanzabend»-Überschriften. Datumsformat nicht
 * im Detail geprüft.</li>
 * <li>{@code SilkkCrawler}: OK. 55 Zeilen mit aktuellen Terminen (bis Dezember 2026).</li>
 * <li>{@code TanzclubWinterthurConsumer}: OK. iCal-Feed liefert Termine bis 2027.</li>
 * <li>{@code HappyAndMadCrawler}: Kaputt. Die Seite listet Paartanz nur noch als Beschreibung, das Datumsschema
 * {@code 2026:} fehlt. Der Crawler liefert nichts. Die Basisklasse von {@code HappyAndMadRule} prüfen.</li>
 * </ul>
 *
 * <h3>Crawler (registriert, nicht aktiv)</h3>
 * <ul>
 * <li>{@code DanceoramaCrawler}: Kaputt. Datumsformat auf der Seite jetzt {@code 22.01.2027, 21:00}, der Parser
 * erwartet {@code d. MMMM yy}. Der Test dazu ist deaktiviert.</li>
 * <li>{@code DancePassionCrawler}: Kaputt. Die Tabelle wird per JavaScript geladen, im HTML fehlt sie.</li>
 * <li>{@code TanzschuleBayerCrawler}: Prüfen. Der Selektor «Allgemeiner Tanzabend» trifft 4 Stellen, technisch ok.
 * Entscheiden, ob er wieder aktiviert werden soll.</li>
 * <li>{@code TanzwerkShCrawler}: Kaputt. Die Seite nutzt jetzt {@code ic-list-event} statt {@code event}, die
 * Selektoren {@code .ic-single-next} und {@code .descshort} greifen nicht.</li>
 * <li>{@code BadenerTanzCenterCrawler}: Tot. Agenda-Seite liefert 404. Kommentar im Code sagt schon «nur noch So
 * Nachmittag», kann entfernt werden.</li>
 * <li>{@code Time2DanceCrawler}: Tot. Seite {@code tanzabend.html} liefert 404.</li>
 * <li>{@code RyvaCrawler}: Tot. Wix-API-Endpunkt liefert 404, der Code kommentiert selbst «da stimmt noch was nicht».</li>
 * </ul>
 *
 * <h3>Rules (registriert, aktiv)</h3>
 * <ul>
 * <li>{@code AnlikerTanzRule}: Prüfen. Muster «1. Samstag im Monat» passt zu 03.04.2027. Die Website nennt aber
 * 09.01.2027, das ist der 2. Samstag.</li>
 * <li>{@code BanditsRule}: Prüfen. Mittwoch 20:00 bis 01:00, CHF 10. Startseite enthält keine Angaben dazu.</li>
 * <li>{@code ChezGeorgesRule}: Nicht prüfbar. Website antwortet nicht.</li>
 * <li>{@code DancersRule}: Plausibel. Samstag ab 20:00 passt. Preis auf der Seite nicht gefunden. Der hart
 * verdrahtete Ostertermin 2019 kann weg.</li>
 * <li>{@code DukesRule}: Plausibel. Mittwoch-Party und Sonntag-Tanzparty stehen auf der Website.</li>
 * <li>{@code HappyAndMadRule}: Plausibel. Dienstag 19:30 bis 24:00 und Freitag/Samstag ab 20:00 passen. Endzeit
 * Fr/Sa im Code 02:00, Website 02:30.</li>
 * <li>{@code HasenstrickRule}: Veraltet vermutlich. Donnerstag-Tanz auf der Startseite nicht zu finden.</li>
 * <li>{@code Meet2DanceRule}: Veraltet in Details. Website: Samstag 20:00 und CHF 20. Code: 20:30 und CHF 10.</li>
 * <li>{@code Tanzwerk101Rule}: Nicht prüfbar. Dienstag 20:30 bis 23:59, Startseite ohne Angaben.</li>
 * <li>{@code TanzcenterRule}: OK. «Dance Night jeden 3. Samstag im Monat» entspricht der Regel. Preis und Zeit
 * nicht geprüft.</li>
 * <li>{@code TanzclubAcademiaRule}: Nicht prüfbar. Startseite ohne Angaben.</li>
 * <li>{@code TanzbarZofingenRule} (inzwischen ersetzt durch Crawler): Tot. Datumsgrenze 15.12.2025 im Code, es werden keine Termine mehr erzeugt.
 * Website: Paartanz am Dienstag, neu auch «Sunday Hop». Die Grenze entfernen und den Sonntag prüfen.</li>
 * <li>{@code UtopiaRule}: Veraltet. Startdatum 23.10.2023 ist ein Montag, die Regel erzeugt Montage. Website:
 * Freitag 18.12.2026. Außerdem Startzeit im Code 19:30.</li>
 * </ul>
 *
 * <h3>Rules (registriert, nicht aktiv)</h3>
 * <ul>
 * <li>{@code SchuetzenhausRule}: Tot. Website: «keine Stubeten mehr». Entfernen.</li>
 * <li>{@code TanzbarBinningenRule}: Veraltet. Website: 1. und 3. Sonntag, 11:00 bis 14:30. Code: Samstage. Der Code
 * kommentiert es schon. Entfernen oder neu schreiben.</li>
 * <li>{@code ZinneSargansRule}: Veraltet. Website: Di/Mi/Do 19:30 bis 01:30. Code: Mi/Fr/Sa 20:00 bis 00:00.</li>
 * <li>{@code GaswerkEventbarRule}: Nicht prüfbar. Startseite ohne Sonntag-Angabe. Code ab 18.08.2019 fest.</li>
 * <li>{@code HomeOfDanceRule}: Nicht prüfbar. Startseite ohne Angaben.</li>
 * <li>{@code PilatusKellerRule}: Nicht prüfbar. Website antwortet mit 403 (Bot-Schutz). Code enthält Feiertage
 * 2019.</li>
 * </ul>
 *
 * <h3>Imports (und nicht registrierte Klassen)</h3>
 * Alle Imports laufen nur beim Start und erzeugen nur Zukunftstermine aus der CSV. Die CSV-Dateien enden spätestens
 * 2024. Die Angaben «Website» unten beruhen auf einer Stichprobe der Startseite per Datumsregex (Zukunftsdaten
 * gefunden ja/nein), nicht auf einer inhaltlichen Prüfung.
 * <ul>
 * <li>{@code TanzArtImport} (aktiv): CSV bis 06/2024. Website: Termine ab März 2027. Umbauen.</li>
 * <li>{@code TanzTreffLocations}: vier Imports (Gasthaus Hämikerberg, Heuboden, Restaurant Raten, Seebadi Seewen),
 * alle aktiv. CSV bis 08/2024. Website tanz-treff.ch listet Termine. Umbauen.</li>
 * <li>{@code DieTanzHalleImport} (nicht aktiv, veraltet): CSV bis 2020. Website: Termine bis 31.12.2026.</li>
 * <li>{@code DancersWorldImport}: CSV bis 2022. Website: Termine ab Januar 2027.</li>
 * <li>{@code HappyDanceDuedingenImport}: CSV bis 2022. Website: Termine ab Dezember 2026.</li>
 * <li>{@code TanzenMitHerzImport}: CSV bis 2022. Website: 1 Treffer.</li>
 * <li>{@code DanceCubeImport}, {@code TanzZentrumImport}, {@code TanzschuleLaederachImport},
 * {@code SaborLatinoImport}, {@code DanceVisionImport} (aktiv): CSV veraltet, Website ohne Zukunftstermine
 * erkannt. Wahrscheinlich tot.</li>
 * <li>{@code BallroomDancingImport}: Tot. Website nicht erreichbar.</li>
 * <li>{@code TanzPunktRynachImport}, {@code TanzEleganzImport}: nicht registriert. Rynach nicht erreichbar,
 * Eleganz ohne Zukunftstermine erkannt.</li>
 * <li>{@code HappyAndMadCrawler} und {@code DanceVisionCrawler}: nicht registriert. Siehe oben.</li>
 * </ul>
 *
 * <h2>Empfohlene nächste Schritte</h2>
 * <ol>
 * <li>Tote Klassen entfernen (Vorschlag: {@code BadenerTanzCenterCrawler}, {@code Time2DanceCrawler},
 * {@code RyvaCrawler}, {@code SchuetzenhausRule}, {@code TanzbarBinningenRule}, {@code BallroomDancingImport},
 * {@code TanzPunktRynachImport}, {@code DanceVisionCrawler}).</li>
 * <li>Aktive Rules korrigieren: {@code UtopiaRule} (Wochentag),
 * {@code Meet2DanceRule}, {@code ZinneSargansRule} (nur falls aktiv bleiben soll), {@code HasenstrickRule}
 * klären.</li>
 * <li>Aktive Crawler reparieren oder ersetzen: {@code DanceInnCrawler}, {@code ChesselhuusCrawler},
 * {@code DanceLoungeCrawler} (nur 1 Termin), {@code HappyAndMadCrawler}, {@code BlueboxConsumer},
 * {@code MarinaLachenCrawler} (Quelle fraglich).</li>
 * <li>Imports umbauen oder ersetzen: {@code TanzArtImport} und {@code TanzTreffLocations} sind aktiv, liefern
 * aber keine Termine. Wenn sie als Quelle für Termine dienen sollen, braucht es einen Crawler oder eine Regel.</li>
 * <li>Nicht prüfbare Provider (ChezGeorges, Pilatus Keller, Tanzwerk101, Bandits, Academia) manuell gegen die
 * Website prüfen.</li>
 * </ol>
 */
package ch.flottesohle.backend.provider;
