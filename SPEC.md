# Arbeitszeiten v1

Freigegebener Umfang aus [Issue #1](https://github.com/JulianLeQuack/arbeitszeiten/issues/1).
Die Kriterien beschreiben das Soll. Testergebnisse und offene Prüfungen stehen im PR.

## Reproduktion

JDK 21, Android SDK mit Plattform 37.2, Build-Tools 36.0.0 und Platform-Tools.
JAVA_HOME und ANDROID_HOME auf die Installationen setzen. Für den ersten Build werden
Gradle, Google Maven, Maven Central und die Android-Testlaufzeit von Robolectric benötigt.

```bash
sdkmanager 'platforms;android-37.2' 'build-tools;36.0.0' platform-tools
bash scripts/check.sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n de.arbeitszeiten/.MainActivity
```

Der Gradle-Wrapper führt Lint, JVM-Tests, Android- und Compose-Tests unter Robolectric
sowie den Debug-Build aus. Für Gerätetests ein separates Testprofil verwenden.
Im Debug-Build unter Einstellungen die Testdaten für drei Jahre erzeugen.
Das ersetzt alle Zeiteinträge. Zum Aufräumen die Testinstallation deinstallieren
und gegebenenfalls die exportierten Testordner löschen. Exporte sind unverschlüsselt.
Für manuelle Testfälle Uhr und Zeitzone des Testgeräts passend wählen.

## 1. Zielgruppe, Nutzerweg und Grenzen

### Zielgruppe
Eine einzelne Person (Julian), Vollzeit bei einem Arbeitgeber der bayerischen Metall- und Elektroindustrie (IG-Metall-Tarif), mit Gleitzeit, Arbeit vor Ort und im Homeoffice. Die App ist ein **privates Werkzeug** zur eigenen Kontrolle. Sie ersetzt nicht die offizielle Zeiterfassung des Arbeitgebers.

### Kern-Nutzerwege
- **N1 Einstempeln vor Ort:** Julian kommt an und tippt in der dauerhaften Benachrichtigung (auch auf dem Sperrbildschirm sichtbar) auf „Einstempeln“. Alternativ nutzt er den Button in der App, die Schnelleinstellungs-Kachel oder das Startbildschirm-Widget. Er bestätigt den Stempel per **Fingerabdruck** oder indem er seinen **Arbeitsausweis (NFC)** ans Handy hält.
- **N2 Ausstempeln vor Ort:** Am Ende des Tages tippt er auf „Ausstempeln“. Die App zieht automatisch 45 Minuten Pause ab und aktualisiert den Gleitzeitsaldo.
- **N3 Warnung vor 10:45:** Ist er lange da, warnt ihn die App rechtzeitig, bevor 10 Std. 45 Min. zwischen Ein- und Ausstempeln erreicht sind (10 Std. Arbeit + 45 Min. Pause).
- **N4 Homeoffice nachtragen:** Er trägt Beginn, Ende und Pausen eines Homeoffice-Tages von Hand ein. Es gibt keinen automatischen Pausenabzug, aber eine Prüfung gegen die gesetzliche Mindestpause.
- **N5 Nachträglich korrigieren:** Er hat vergessen zu stempeln, oder eine Zeit stimmt nicht. Er trägt nach oder korrigiert. Jede Änderung wird protokolliert.
- **N6 Gleitzeit verfolgen:** Er sieht den aktuellen Saldo, den Verlauf als Diagramm und die Historie pro Tag, Woche, Monat und Jahr.
- **N7 Urlaub planen:** Er plant Urlaubstage im Kalender, sieht Resturlaub und bekommt Brückentag-Vorschläge.
- **N10 Ausweis anlernen:** Er hält einmalig seinen Arbeitsausweis ans Handy, damit die App ihn als Bestätigung akzeptiert.
- **N8 Tarif einstellen:** Er pflegt Wochenstundensoll, Arbeitstage, Urlaubsanspruch, Gleitzeitgrenzen usw., jeweils mit einem Gültigkeitsdatum.
- **N9 Sichern und wiederherstellen:** Er exportiert alle Daten als CSV-Ordner mit Datum und Uhrzeit im Namen und kann die App daraus vollständig wiederherstellen.

### Grenzen (bestätigt)
- Nur Android-Smartphone. Kein iOS, kein Web, kein Wear OS.
- Alle Daten bleiben lokal auf dem Gerät. Kein Konto, kein Server, keine Cloud, keine Analyse- oder Werbe-SDKs, keine Internet-Berechtigung.
- Kostenlos, keine kostenpflichtigen Dienste.
- Ein Arbeitgeber, ein Nutzerprofil.
- „Viele Features, aber nur sinnvolle“: Kein Funktionsumfang ohne klaren Nutzen für die Wege N1–N9.

### Ausdrücklich draußen in v1 (Vorschlag)
- Automatisches Stempeln per GPS/Geofence oder WLAN-Erkennung (Akku, Datenschutz, Standortberechtigung). Kandidat für später.
- Synchronisation mit dem Zeiterfassungssystem des Arbeitgebers.
- Mehrere Arbeitgeber oder Projekte/Kostenstellen.
- Lohn- und Zuschlagsberechnung.
- Echte Sperrbildschirm-Widgets: Google unterstützt sie offiziell nur auf Tablets ([Android Developers Blog](https://android-developers.googleblog.com/2025/03/widgets-on-lock-screen-faq.html)). Die dauerhafte Benachrichtigung übernimmt diese Rolle.

---

## 2. Entscheidungen und offene Fragen

### 2.1 Bestätigt von Julian
| # | Entscheidung |
|---|---|
| B1 | Stempeln über eine **dauerhafte Benachrichtigung** mit Buttons „Einstempeln“ und „Ausstempeln“, über einen Button in der App, oder nachträglich von Hand. |
| B2 | **Export als CSV** in einen Ordner mit Namen nach Datum und Uhrzeit, alle Dateien darin. **Wiederherstellung** der App aus diesem Ordner. |
| B3 | **Vor Ort:** immer 45 Minuten Pause automatisch abziehen, außer die Regel wird für einen einzelnen Tag überschrieben. |
| B4 | **Homeoffice:** Zeiten und Pausen werden von Hand eingetragen, kein automatischer Abzug. |
| B5 | Manuell eingegebene Pausen ersetzen den automatischen Abzug. |
| B6 | Deutsche Gesetze beachten. Erinnerung, bevor zwischen Ein- und Ausstempeln **10:45 Std.** überschritten werden. |
| B7 | Gleitzeittracker mit Historie und Verlauf. Urlaubstage planbar. |
| B8 | Tarif einstellbar: Wochenstundensoll, Urlaubsanspruch, maximale Gleitzeit usw. |
| B9 | Ein Arbeitgeber, Bundesland **Bayern**, Tarif IG Metall (Metall- und Elektroindustrie). |
| B10 | Viele Features, aber nur sinnvolle. Stack und Design werden im Issue vorgegeben. |
| B11 | **Urlaub kann nicht ins Folgejahr mitgenommen werden.** Resturlaub verfällt am 31.12. |
| B12 | **Maximale Gleitzeit: 240 Std.** (Plusgrenze). |
| B13 | **Stempeln wird bestätigt** per Fingerabdruck **oder** per NFC mit dem Arbeitsausweis. |

### 2.2 Vorschläge von Claude (mit der Freigabe bestätigt)
| # | Vorschlag | Grund |
|---|---|---|
| V1 | Stack: **Kotlin, Jetpack Compose, Material 3**, Architektur MVVM + Repository, **Room** (SQLite), **DataStore** für Einstellungen, **Hilt** für DI, **Glance** für das Widget, **WorkManager** für Hintergrundaufgaben, **AlarmManager** für zeitkritische Warnungen. Gradle mit Version Catalog, jeweils aktuelle stabile Versionen. | Offizieller, moderner Android-Standard. |
| V2 | **minSdk 26** (Android 8.0), **targetSdk = aktuelle stabile API**. | Deckt praktisch alle Geräte ab. Muss zu Julians Gerät passen (siehe O1). |
| V3 | App-Sprache **nur Deutsch**, deutsches Datums- und Zahlenformat, 24-Stunden-Uhr, Wochenbeginn Montag. | Einziger Nutzer. |
| V4 | Zusätzlich zur Benachrichtigung: **Schnelleinstellungs-Kachel** und **Startbildschirm-Widget**. | Schnelles Stempeln ohne App-Start. |
| V5 | Alle Tarif- und Gesetzeswerte sind **Einstellungen mit Gültigkeitsdatum**, nicht fest im Code. Voreinstellungen siehe 2.4. | Tarife und Gesetze ändern sich. Zum ArbZG läuft eine politische Reformdebatte ([Bundestag WD 6 – 004/26](https://www.bundestag.de/resource/blob/1161658/WD-6-004-26.pdf)). Alte Zeiträume rechnen weiter mit den damals gültigen Werten. |
| V6 | Bei Homeoffice-Tagen mit zu kurzer Pause (< gesetzliches Minimum) erscheint eine **Warnung**. Die App ändert die Eingabe nicht still. Optional (Einstellung, Standard aus): gesetzliche Mindestpause automatisch ergänzen. | Keine stillen Änderungen an bewusst eingegebenen Daten. |
| V7 | Distribution als **privates APK** (Sideload), signiert mit eigenem Schlüssel außerhalb des Repos. CI baut nur ein Debug-APK. | Kein Play-Store-Aufwand. Siehe O2. |
| V8 | Optionale **App-Sperre** per Biometrie oder Geräte-PIN (Standard aus). | Arbeitszeiten sind persönliche Daten. |
| V10 | Umsetzung der Stempelbestätigung (B13) wie in F10: Bestätigungsbildschirm mit Fingerabdruck-Abfrage und gleichzeitig NFC-Lesemodus; der Ausweis wird nur über seine Kennung (UID) erkannt, gespeichert wird nur ein gesalzener SHA-256-Hash, die Karte wird nie beschrieben. | Datensparsam; Arbeitgeberausweis bleibt unberührt. |
| V9 | Optional **automatische Sicherung** wöchentlich in einen einmal gewählten Ordner, die letzten N Sicherungen werden behalten (Standard aus, N = 10). | Schutz vor Datenverlust ohne Cloud. |

### 2.3 Offene Fragen (blockieren den Start nicht, Standard in Klammern)
| # | Frage |
|---|---|
| O1 | Welches Handy und welche Android-Version? (minSdk 26) |
| O2 | Nur privates APK oder später Play Store? (privates APK) |
| O3 | Gibt es eine **Kernzeit**? (keine; optional einstellbar mit Warnung, wenn außerhalb gestempelt wird) |
| O4 | Julian erwähnte offizielle Pausen „15 Min. um 9 und 30 Min. um 12“. Reicht der pauschale Abzug von 45 Min., oder sollen feste **Pausenfenster** hinterlegt werden, die nur abgezogen werden, wenn man in dem Zeitraum anwesend war? (pauschal 45 Min., Pausenfenster als optionale Regel vorbereitet) |
| O5 | Tarifwerte (Wochenstunden, Urlaub, freie Tage 24.12./31.12., T-ZUG-Freistellungstage, Gleitzeitgrenzen) bitte mit dem eigenen Vertrag bzw. der Betriebsvereinbarung abgleichen. (Voreinstellungen aus 2.4) |
| O7 | Zählt eine Lücke zwischen zwei Stempelpaaren vor Ort (z. B. Arzttermin) als Pause, sodass die 45-Min.-Pauschale entfällt oder sich verkürzt? (nein, Pauschale gilt immer, siehe A6) |
| O8 | Minusgrenze der Gleitzeit? (−240 Std., symmetrisch zu B12) |
| O9 | Falls kein Fingerabdruck möglich ist (z. B. nasser Finger) und kein Ausweis dabei: Geräte-PIN als Ersatz erlauben? (ja) |
| O10 | Brauchen auch **nachträgliche Einträge** und Korrekturen eine Bestätigung? (nein, nur Live-Stempeln) |
| O11 | Ist der Arbeitsausweis vom Handy lesbar? Manche Ausweise (z. B. LEGIC) oder Karten mit zufälliger UID funktionieren mit Android-NFC nicht. Die App prüft das beim Anlernen (A64). (Ersatz: Fingerabdruck) |
| O6 | Liegt der Arbeitsort in einer Gemeinde mit Feiertag **Mariä Himmelfahrt** (15.08.)? (ja, München) |

### 2.4 Voreinstellungen (alle änderbar)
| Wert | Voreinstellung | Quelle / Hinweis |
|---|---|---|
| Wochenstundensoll | 35,0 Std. | Tarifliche Wochenarbeitszeit M+E (siehe [IG Metall Tariflexikon Arbeitszeit](https://www.igmetall.de/tarif/tariflexikon/arbeitszeit2)); individuell abweichend möglich |
| Arbeitstage | Mo–Fr, Soll gleichmäßig verteilt (7,0 Std./Tag) | Pro Wochentag überschreibbar |
| Urlaubsanspruch | 30 Arbeitstage/Jahr | [MTV M+E Bayern](https://allgaeu.igmetall.de/download/20180401_Manteltarifvertrag_ME_Bayern.pdf); mit O5 bestätigen |
| Resturlaub-Übertrag | **Kein Übertrag**, Resturlaub verfällt am 31.12. Hinweise am 01.10. und 01.12., wenn Resturlaub nicht verplant ist | B11 |
| Gleitzeit max. Plus / Minus | +240 Std. / −240 Std. | Plus: B12; Minus: O8 |
| Automatische Pause vor Ort | 45 Min. | B3 |
| Höchstarbeitszeit/Tag | 10 Std. netto | [§ 3 ArbZG](https://www.gesetze-im-internet.de/arbzg/BJNR117100994.html) |
| Mindestpausen | 30 Min. ab > 6 Std., 45 Min. ab > 9 Std., Abschnitte ≥ 15 Min. | [§ 4 ArbZG](https://www.gesetze-im-internet.de/arbzg/BJNR117100994.html) |
| Mindestruhezeit | 11 Std. | [§ 5 ArbZG](https://www.gesetze-im-internet.de/arbzg/__5.html) |
| Anwesenheitsgrenze | 10:45 Std. zwischen Ein- und Ausstempeln | B6 (= 10 Std. + 45 Min.) |
| Vorwarnungen | 30 Min. und 15 Min. vor der Grenze, dann bei Erreichen | Einstellbar |
| Feiertage | Bayern, inkl. Mariä Himmelfahrt; Augsburger Friedensfest aus | Lokal berechnet, keine Online-Abfrage |
| Sonderfreie Tage | 24.12. und 31.12. als freie Tage ohne Sollzeit | Mit O5 bestätigen |
| Stempelbestätigung | An: Fingerabdruck **oder** NFC-Ausweis, Geräte-PIN als Ersatz | B13, O9 |

### 2.5 Begriffe und Rechenregeln (verbindlich für die Umsetzung)
- **Anwesenheit (brutto)** = Ausstempeln − Einstempeln, summiert über alle Stempelpaare eines Tages.
- **Pause** = vor Ort: 45 Min. (Tagesregel überschreibbar); bei manuell erfassten Pausen deren Summe; bei Homeoffice die eingetragenen Pausen.
- **Arbeitszeit (netto)** = Anwesenheit − Pause, nie negativ.
- **Tagessoll** = Wochensoll / Anzahl Arbeitstage, 0 an Feiertagen, Sonderfreitagen und Wochenenden. Urlaub, Krankheit, Sonderurlaub und Freistellung gelten als **Soll erfüllt** (Saldo ±0). Ein **Gleittag** hat Soll, aber keine Ist-Zeit (Saldo −Tagessoll).
- **Tagessaldo** = netto − Tagessoll. **Gleitzeitsaldo** = Anfangssaldo + Summe der Tagessalden ab Startdatum.
- **Arbeitstag über Mitternacht:** Der Tag gehört zum Datum des Einstempelns.
- Zeiten werden minutengenau gespeichert (`Instant` + Zeitzone). Sommer-/Winterzeitwechsel ergeben korrekte Dauern (z. B. 23:00–07:00 in der Umstellungsnacht = 7 bzw. 9 Std.).
- Alle Rechenregeln liegen in einem reinen Kotlin-Modul ohne Android-Abhängigkeit und sind vollständig unit-getestet.

### 2.6 Tagesarten
Arbeit vor Ort · Homeoffice · Dienstreise · Urlaub (ganz/halb) · Gleittag (ganz/halb) · Krank · Kind krank · Sonderurlaub · Freistellung (z. B. T-ZUG) · Schulung · Feiertag (automatisch) · Sonderfreier Tag (automatisch). Ein Tag kann gemischt sein, z. B. halber Urlaub + 3,5 Std. vor Ort.

### 2.7 Design-Vorgaben
- **Material 3** mit Dynamic Color (Android 12+), sonst eigenes Farbschema mit ruhigem Petrol/Blau als Primärfarbe. Hell- und Dunkelmodus, folgt dem System.
- Zustandsfarben konsistent: Grün = Saldo positiv / im Rahmen, Orange = Vorwarnung, Rot = Grenze erreicht / Verstoß. Farbe nie als einziges Signal, immer mit Icon oder Text.
- **Navigation:** untere Leiste mit 4 Zielen: *Heute*, *Kalender*, *Auswertung*, *Einstellungen*.
- **Heute:** großer runder Fortschrittsring (netto vs. Tagessoll, äußerer Ring bis 10:45-Grenze), laufender Timer, großer Stempel-Button (FAB-Größe, Daumenbereich), Kacheln: „Soll erreicht um …“, „Spätestens gehen um …“ (10:45-Grenze), „Gleitzeitsaldo“, „Resturlaub“.
- **Kalender:** Monatsansicht mit farbigen Markierungen je Tagesart, Tippen öffnet den Tag, langes Drücken oder Mehrfachauswahl zum Planen (z. B. Urlaub über mehrere Tage).
- **Auswertung:** Gleitzeitverlauf als Liniendiagramm (Woche/Monat/Jahr/alles), Balken Netto pro Tag gegen Soll, Statistiken.
- Barrierefreiheit: Touch-Ziele ≥ 48 dp, TalkBack-Beschriftungen für alle Bedienelemente, Schriftgröße bis 200 % ohne abgeschnittenen Text.
- Kein Onboarding-Karussell. Beim ersten Start ein kurzer Einrichtungsassistent (4 Schritte: Tarif, Startdatum + Anfangssaldo + Resturlaub des laufenden Jahres, Stempelbestätigung + Ausweis anlernen, Berechtigungen).

### 2.8 Berechtigungen und Android-Besonderheiten
- `POST_NOTIFICATIONS` (Android 13+), im Assistenten erklärt angefragt. Ohne Erlaubnis funktioniert die App, zeigt aber einen Hinweis.
- Seit Android 14 können Nutzer dauerhafte Benachrichtigungen wegwischen ([Android 14 Verhaltensänderungen](https://developer.android.com/about/versions/14/behavior-changes-all)). Die App stellt die Benachrichtigung nach dem Wegwischen beim nächsten App-Start oder Stempeln wieder her und bietet in den Einstellungen „Benachrichtigung wiederherstellen“.
- Exakte Alarme sind ab Android 14 standardmäßig verweigert ([Android-Doku](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms)). Die App fragt `SCHEDULE_EXACT_ALARM` erklärt an. Ohne Erlaubnis nutzt sie ungenaue Alarme und zeigt den Hinweis „Warnungen können sich verspäten“.
- Nach Neustart des Geräts und nach Zeitzonen- oder Uhrzeitänderung werden Alarme neu geplant (`BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED`).
- Export/Import über das Storage Access Framework (Ordnerauswahl), keine allgemeine Speicherberechtigung.
- Keine `INTERNET`-Berechtigung im Manifest.
- `USE_BIOMETRIC` über AndroidX Biometric (`BiometricPrompt`), `NFC`-Berechtigung, NFC als optionales Feature (`android:required="false"`). NFC-Tags werden nur bei entsperrtem Bildschirm gelesen ([NFC basics](https://developer.android.com/develop/connectivity/nfc/nfc)); ein Tippen auf den Benachrichtigungs-Button vom Sperrbildschirm führt daher erst über die Geräteentsperrung zum Bestätigungsbildschirm.

---

## 3. Funktionsumfang v1

### F1 Stempeln
- Ein-/Ausstempeln über Benachrichtigung, App-Button, Schnelleinstellungs-Kachel, Startbildschirm-Widget. Alle Wege nutzen denselben Use-Case.
- Beim Einstempeln Auswahl der Tagesart „Vor Ort“ (Standard) oder „Homeoffice“, im Widget/Benachrichtigung per Standard aus den Einstellungen.
- Mehrere Stempelpaare pro Tag möglich (z. B. Arzttermin zwischendurch).
- Doppeltippen-Schutz: zwei Stempelaktionen innerhalb von 60 Sek. werden als eine behandelt; nach dem Stempeln 5 Sek. „Rückgängig“.
- Dauerhafte Benachrichtigung zeigt Status, Einstempelzeit, aktuelle Nettozeit und „Spätestens gehen um“.

### F2 Nachtragen und Korrigieren
- Tag öffnen → Stempelpaare, Pausen, Tagesart, Notiz bearbeiten.
- Tagesregel „Pause überschreiben“ (z. B. 30 Min. statt 45 Min.) für einen einzelnen Tag.
- **Änderungsprotokoll:** jede Änderung an einem vergangenen Tag mit Zeitpunkt, altem und neuem Wert; im Tag einsehbar.
- **Vergessen auszustempeln:** Ist beim Öffnen der App oder um 23:59 noch eingestempelt, fragt die App nach der Gehzeit (Vorschlag: Einstempeln + Tagessoll + Pause). Ein Stempelpaar mit offener Endzeit länger als 16 Std. ist ungültig und wird markiert.

### F3 Gesetzes- und Tarifwächter
- Vorwarnungen und Warnung bei Erreichen der 10:45-Anwesenheitsgrenze (N3) als Benachrichtigung mit hoher Priorität, Ton/Vibration einstellbar.
- Warnung beim Einstempeln, wenn seit dem letzten Ausstempeln < 11 Std. Ruhezeit liegen, mit Uhrzeit, ab der 11 Std. erreicht sind.
- Warnung bei Arbeit an Sonn- und Feiertagen.
- Warnung, wenn eine manuelle Pause unter dem gesetzlichen Minimum liegt (V6).
- Warnung bei Annäherung an maximale Gleitzeit (Plus und Minus), Schwelle einstellbar (Standard 90 %).
- Optionale Kernzeit-Warnung (O3).
- Verstöße werden im Tag und in der Auswertung markiert („3 Tage über 10 Std. im Monat“).

### F4 Gleitzeit
- Saldo jederzeit sichtbar (Heute, Widget, Benachrichtigung).
- Anfangssaldo zum Startdatum einstellbar.
- Manuelle Saldo-Korrekturbuchung mit Begründung (z. B. Abgleich mit der offiziellen Zeiterfassung), erscheint im Verlauf.
- Historie: Liste pro Tag/Woche/Monat mit Soll, Ist, Saldo; Liniendiagramm des Saldoverlaufs.

### F5 Urlaub und Abwesenheiten
- Urlaub, Gleittage und andere Abwesenheiten im Kalender planen (einzeln oder Zeitraum, ganz oder halb).
- Urlaubskonto: Anspruch, genommen, geplant, Rest (kein Übertrag, B11). Wochenenden, Feiertage und Sonderfreitage zählen nicht als Urlaubstage.
- Warnung beim Planen, wenn der Resturlaub nicht reicht. Hinweis vor Jahresende, wenn Resturlaub noch nicht verplant ist (verfällt am 31.12.). Urlaub im Folgejahr kann erst gegen den neuen Anspruch geplant werden.
- **Brückentag-Vorschläge:** zeigt für das Jahr, wo mit wenigen Urlaubstagen viele zusammenhängende freie Tage entstehen (z. B. „1 Tag Urlaub → 4 Tage frei“).
- Geplante Gleittage reduzieren den prognostizierten Saldo.

### F6 Tarif und Einstellungen
- Alle Werte aus 2.4, jeweils als Versionen mit „gültig ab“. Rückwirkende Änderungen fragen nach und rechnen betroffene Salden neu.
- Soll pro Wochentag einzeln einstellbar (z. B. Freitag kürzer).
- Feiertagsoptionen (Mariä Himmelfahrt, Augsburger Friedensfest), Sonderfreie Tage frei definierbar.

### F7 Auswertung
- Monatsübersicht: Soll, Ist, Saldo, Urlaubstage, Krankheitstage, Homeoffice-Quote, Durchschnitt Ankunft/Gehen, Verstöße.
- Diagramme: Gleitzeitverlauf, Netto pro Tag vs. Soll, Verteilung vor Ort / Homeoffice.
- Prognose: Saldo zum Monats-/Jahresende bei Soll-Erfüllung, unter Berücksichtigung geplanter Gleittage.

### F8 Export, Sicherung, Wiederherstellung
- Export erzeugt im gewählten Ordner einen Unterordner `Arbeitszeiten_YYYY-MM-DD_HH-mm-ss` mit:
  - `manifest.csv` (Schema-Version, App-Version, Exportzeitpunkt, Zeilenzahl und SHA-256 je Datei)
  - `stempel.csv`, `tage.csv`, `pausen.csv`, `abwesenheiten.csv`, `korrekturen.csv`, `aenderungsprotokoll.csv`, `tarif_versionen.csv`, `einstellungen.csv`, `feiertage_sonderfrei.csv`
  - optional `auswertung_monate.csv` (berechnete Monatswerte, nur zur Ansicht, wird beim Import ignoriert)
- CSV: UTF-8 mit BOM, Trennzeichen Semikolon, Kopfzeile, ISO-8601-Zeitstempel mit Offset, Dezimalpunkt; damit öffnet Excel (deutsch) die Dateien korrekt.
- Wiederherstellung: Ordner wählen → Prüfung (Manifest, Prüfsummen, Schema) → Vorschau („1.234 Stempel, 2023-01-02 bis 2026-12-18“) → Bestätigung → **alle** bisherigen Daten werden atomar ersetzt. Bei jedem Fehler bleibt der alte Stand unverändert.
- Vor jeder Wiederherstellung legt die App automatisch eine Sicherung des aktuellen Stands an.
- Optionale automatische Sicherung (V9).

### F9 Widget, Kachel, Komfort
- Startbildschirm-Widget (Glance), 2 Größen: klein (Status + Button), mittel (zusätzlich Netto heute, Saldo, „Gehen um“).
- Schnelleinstellungs-Kachel: Status, Tippen stempelt.
- App-Shortcuts (langes Drücken aufs App-Icon): „Einstempeln“, „Ausstempeln“, „Tag nachtragen“.
- Notiz pro Tag.
- Optionale App-Sperre (V8).

### F10 Stempelbestätigung (Fingerabdruck oder NFC-Ausweis)
- Einstellung „Stempeln bestätigen“: aus / an (Standard an). Gilt für alle Stempelwege (Benachrichtigung, App, Kachel, Widget, Shortcut).
- Beim Stempeln öffnet sich ein kompakter Bestätigungsbildschirm: Fingerabdruck-Abfrage und gleichzeitig NFC-Lesemodus mit Text „Finger auflegen oder Ausweis anhalten“. Was zuerst gelingt, bestätigt. Abbrechen oder 30 Sek. ohne Bestätigung → kein Stempel.
- Der Stempelzeitpunkt ist der Zeitpunkt des Tippens, nicht der Bestätigung.
- **Ausweis anlernen** (Einstellungen und Assistent): Ausweis zweimal anhalten; gleiche UID → gespeichert als gesalzener Hash mit Namen (z. B. „Werksausweis“). Mehrere Ausweise möglich, einzeln löschbar.
- Unbekannte Karte → Meldung „Unbekannter Ausweis“, kein Stempel.
- Gerät ohne NFC, NFC aus oder kein Fingerabdruck eingerichtet → die jeweils andere Methode, sonst Geräte-PIN (O9); Hinweis mit Link zu den Systemeinstellungen.
- Optional (Standard aus): **Schnellstempeln per Ausweis** – Ausweis an das entsperrte Handy halten stempelt direkt ein bzw. aus, ohne vorher zu tippen.
- Im Stempel wird die Bestätigungsart gespeichert (Fingerabdruck / Ausweis / PIN / ohne) und im Tag angezeigt; Teil des CSV-Exports.

---

## 4. Abnahmekriterien und Testplan

A1–A5 gelten mit ausgeschalteter Stempelbestätigung; mit Bestätigung kommen A60–A67 hinzu.

Legende Test: **U** = JVM-Unit-Test (Rechenmodul), **R** = Robolectric- oder Room-Test, **UI** = Compose-UI-Test (Robolectric, ohne Emulator lauffähig in CI), **M** = manuelle Prüfung im Emulator/Gerät durch den Reviewer.

### Stempeln
| ID | Ausgangslage | Aktion | Soll | Test | Nutzerweg |
|---|---|---|---|---|---|
| A1 | Nicht eingestempelt, Benachrichtigungen erlaubt | „Einstempeln“ in der Benachrichtigung um 07:30 | Stempel 07:30 gespeichert, Benachrichtigung zeigt „Eingestempelt seit 07:30“ und Button „Ausstempeln“ | R, M | N1 |
| A2 | Eingestempelt seit 07:30, vor Ort | „Ausstempeln“ um 16:15 | Anwesenheit 8:45, Pause 0:45, netto 8:00, Tagessaldo +1:00 bei Soll 7:00 | U, R, M | N2 |
| A3 | Nicht eingestempelt | Stempeln über App-Button, Kachel, Widget, App-Shortcut | Jeder Weg erzeugt genau einen Stempel; Status in App, Benachrichtigung, Kachel und Widget innerhalb 2 Sek. gleich | R, M | N1 |
| A4 | Gerade eingestempelt | Innerhalb 60 Sek. erneut tippen | Kein zweiter Stempel | U | N1 |
| A5 | Gerade gestempelt | „Rückgängig“ innerhalb 5 Sek. | Stempel entfernt, Status wie vorher | R | N1 |
| A6 | Mehrere Paare: 07:00–11:00, 12:30–16:30 vor Ort | Tagesberechnung | Anwesenheit 8:00, Pause 0:45 (Pauschale), netto 7:15 | U | N2 |
| A7 | Eingestempelt seit 22:00 | Ausstempeln 06:00 am Folgetag | Tag gehört zum Datum des Einstempelns, Anwesenheit 8:00 | U | N2 |
| A8 | Eingestempelt 23:00 in der Nacht der Zeitumstellung (Herbst/Frühjahr) | Ausstempeln 07:00 | Anwesenheit 9:00 bzw. 7:00 | U | N2 |
| A9 | Benachrichtigung weggewischt (Android 14+) | App öffnen oder stempeln | Benachrichtigung ist wieder da | M | N1 |
| A10 | Benachrichtigungen verweigert | App nutzen | Stempeln funktioniert in App; Hinweis mit Button zu den Systemeinstellungen | UI | N1 |

### Pausen
| ID | Ausgangslage | Aktion | Soll | Test | Nutzerweg |
|---|---|---|---|---|---|
| A11 | Vor-Ort-Tag 07:00–15:00, keine manuelle Pause | Berechnung | Pause 0:45, netto 7:15 | U | N2 |
| A12 | Wie A11, Tagesregel „Pause 30 Min.“ | Berechnung | Pause 0:30, netto 7:30; nur dieser Tag betroffen | U, UI | N5 |
| A13 | Vor-Ort-Tag mit manuell erfasster Pause 12:00–12:20 | Berechnung | Pause 0:20 (manuell ersetzt Pauschale), Warnung „unter gesetzlicher Mindestpause“ | U | N5 |
| A14 | Homeoffice 08:00–17:00 mit Pause 12:00–12:45 | Speichern | netto 8:15, keine Pauschale, keine Warnung | U, UI | N4 |
| A15 | Homeoffice 08:00–15:00 ohne Pause | Speichern | netto 7:00, Warnung „30 Min. Pause gesetzlich vorgeschrieben“, Daten unverändert gespeichert | U, UI | N4 |
| A16 | Wie A15, Option „Mindestpause ergänzen“ an | Speichern | Pause 0:30, netto 6:30, Hinweis auf Ergänzung | U | N4 |
| A17 | Vor-Ort-Tag 0:30 Anwesenheit | Berechnung | Netto nie negativ: 0:00, Pause 0:30 | U | N2 |

### Gesetzeswächter
| ID | Ausgangslage | Aktion | Soll | Test | Nutzerweg |
|---|---|---|---|---|---|
| A18 | Eingestempelt 07:00 vor Ort | Zeit vergeht | Vorwarnungen 17:15 und 17:30, Warnung 17:45 („10:45 erreicht“) | U (Planung), M | N3 |
| A19 | Wie A18, vor 17:15 ausgestempelt | – | Alle geplanten Warnungen storniert | R | N3 |
| A20 | Wie A18, Gerät um 10:00 neu gestartet | Zeit vergeht | Warnungen kommen trotzdem | M | N3 |
| A21 | Exakte Alarme nicht erlaubt | App öffnen | Hinweis „Warnungen können sich verspäten“ mit Button zur Erlaubnis; Warnungen werden ungenau geplant | UI, M | N3 |
| A22 | Zwei Paare 06:00–12:00 und 13:00–18:00 | Planung | Grenze bezieht sich auf erstes Ein- bis letztes Ausstempeln (10:45 → 16:45) | U | N3 |
| A23 | Gestern 21:00 ausgestempelt | Einstempeln 07:00 | Warnung „Ruhezeit nur 10 Std., 11 Std. erreicht um 08:00“; Stempeln trotzdem möglich | U, UI | N1 |
| A24 | Sonntag oder Feiertag | Einstempeln | Hinweis „Arbeit am Sonn-/Feiertag“ | U | N1 |
| A25 | Saldo erreicht 216 Std. (90 % von 240) | Ausstempeln | Warnung mit aktuellem Saldo und Grenze 240 Std. | U, R | N6 |

### Nachtragen und Korrektur
| ID | Ausgangslage | Aktion | Soll | Test | Nutzerweg |
|---|---|---|---|---|---|
| A26 | Vergangener Tag ohne Einträge | Tag nachtragen 08:00–16:30 vor Ort | Tag gespeichert, Saldo neu berechnet | R, UI | N5 |
| A27 | Bestehender Tag | Einstempelzeit ändern | Eintrag im Änderungsprotokoll mit alt/neu/Zeitpunkt | R | N5 |
| A28 | Eingabe Ende vor Beginn oder überlappende Paare | Speichern | Speichern verhindert, Fehlermeldung am Feld | U, UI | N5 |
| A29 | Gestern vergessen auszustempeln | App öffnen | Dialog fragt Gehzeit, Vorschlag = Beginn + Soll + Pause | UI | N5 |
| A30 | Eintrag in der Zukunft | Speichern | Verhindert (außer Abwesenheiten wie Urlaub) | U | N5 |

### Gleitzeit
| ID | Ausgangslage | Aktion | Soll | Test | Nutzerweg |
|---|---|---|---|---|---|
| A31 | Anfangssaldo +5:00, eine Woche mit +1:00, −0:30, 0, +0:15, Urlaub | Saldo | +5:45 | U | N6 |
| A32 | Feiertag Mo, Soll 35 Std./5 Tage | Wochensoll | 28:00 | U | N6 |
| A33 | Gleittag geplant | Saldo | −7:00 an diesem Tag | U | N6 |
| A34 | Korrekturbuchung −2:00 mit Begründung | Speichern | Saldo −2:00, Buchung im Verlauf sichtbar | R, UI | N6 |
| A35 | Daten über 2 Jahre | Auswertung öffnen | Diagramm zeigt Saldoverlauf; Filter Woche/Monat/Jahr/alles; Laden < 1 Sek. bei 3 Jahren Testdaten | R, M | N6 |
| A36 | Tarif ab 01.07. auf 30 Std. geändert | Saldo Juni und Juli | Juni mit 35, Juli mit 30 Std. Soll berechnet | U | N8 |

### Urlaub und Feiertage
| ID | Ausgangslage | Aktion | Soll | Test | Nutzerweg |
|---|---|---|---|---|---|
| A37 | Anspruch 30, nichts genommen | Urlaub Mo–Fr in Woche mit Feiertag planen | 4 Urlaubstage abgezogen, Rest 26 | U, UI | N7 |
| A38 | Rest 2 Tage | 5 Tage planen | Warnung „Resturlaub reicht nicht“, Speichern nach Bestätigung möglich | UI | N7 |
| A39 | Halber Urlaubstag + 3:30 vor Ort | Berechnung | Urlaub 0,5; Saldo ±0 bei Tagessoll 7:00 | U | N7 |
| A40 | Jahr 2027, Bayern | Feiertage | Alle bayerischen gesetzlichen Feiertage korrekt, inkl. bewegliche (Ostern-basiert) und Mariä Himmelfahrt; Test für 2024–2030 gegen feste Referenzliste | U | N7 |
| A41 | 24.12. und 31.12. als Sonderfrei | Tagessoll | 0:00, kein Urlaubsabzug | U | N7 |
| A42 | Jahr mit Feiertag am Donnerstag | Brückentag-Vorschläge | Freitag wird vorgeschlagen: „1 Tag Urlaub → 4 Tage frei“ | U | N7 |
| A43 | Resturlaub 5 Tage, nicht verplant | Am 01.12. | Hinweis „5 Urlaubstage verfallen am 31.12.“; am 01.01. Rest neu = Anspruch, alter Rest nicht übertragen | U | N7 |

### Export und Wiederherstellung
| ID | Ausgangslage | Aktion | Soll | Test | Nutzerweg |
|---|---|---|---|---|---|
| A44 | Testdatenbank mit allen Tabellen | Export am 18.12.2026 14:03:05 | Ordner `Arbeitszeiten_2026-12-18_14-03-05` mit allen Dateien aus F8; Manifest mit korrekten Zeilenzahlen und Prüfsummen | R | N9 |
| A45 | Export aus A44 | Neue Installation, Wiederherstellen | Alle Daten identisch (Rundlauf-Test: Export → Import → Export ergibt inhaltsgleiche CSVs) | R | N9 |
| A46 | Export mit manipulierter Datei (Prüfsumme falsch) oder fehlender Datei | Wiederherstellen | Abbruch mit Meldung, welche Datei betroffen ist; alter Datenstand unverändert | R | N9 |
| A47 | Export mit fehlerhafter Zeile (z. B. ungültiges Datum in Zeile 57) | Wiederherstellen | Abbruch mit Datei und Zeilennummer; nichts geändert | R | N9 |
| A48 | Export mit neuerer Schema-Version | Wiederherstellen | Abbruch „Sicherung stammt aus neuerer App-Version“ | R | N9 |
| A49 | Bestehende Daten | Wiederherstellen bestätigen | Vorher automatische Sicherung angelegt; Vorschau zeigt Anzahl und Zeitraum | R, UI | N9 |
| A50 | CSV in Excel (deutsch) öffnen | – | Umlaute korrekt, Spalten getrennt | M | N9 |
| A51 | Automatische Sicherung an, N = 10, 11. Sicherung | Wöchentliche Ausführung | Älteste Sicherung gelöscht, 10 bleiben | R | N9 |

### Einstellungen, Design, Qualität
| ID | Ausgangslage | Aktion | Soll | Test | Nutzerweg |
|---|---|---|---|---|---|
| A52 | Erster Start | Assistent durchlaufen | Tarif, Startdatum, Anfangssaldo, Resturlaub, Stempelbestätigung/Ausweis und Berechtigungen erfasst; danach Heute-Ansicht | UI | N8 |
| A53 | Tarif rückwirkend geändert | Speichern | Rückfrage, danach Salden ab „gültig ab“ neu berechnet | U, UI | N8 |
| A54 | Heute-Ansicht, eingestempelt 07:00 vor Ort, Soll 7:00 | Anzeigen | „Soll erreicht um 14:45“, „Spätestens gehen um 17:45“, Ring zeigt Fortschritt | UI | N1 |
| A55 | Dunkelmodus, Schriftgröße 200 % | Alle Hauptansichten | Lesbar, kein abgeschnittener Text, Kontrast ausreichend | M | – |
| A56 | TalkBack an | Stempeln, Tag nachtragen | Alle Bedienelemente beschriftet und erreichbar | M | N1, N5 |
| A57 | APK-Manifest | Prüfen | Keine `INTERNET`-Berechtigung, keine Analyse-/Werbe-Bibliotheken | R (Manifest-Test), M | – |
| A58 | App-Sperre an | App öffnen | Biometrie/PIN erforderlich; Benachrichtigungs-Buttons stempeln weiterhin ohne Entsperren der App | M | N1 |
| A59 | Repo | `bash scripts/check.sh` in frischer Umgebung | Läuft ohne Secrets: Lint, alle U/R/UI-Tests, `assembleDebug` erfolgreich | CI | – |

### Stempelbestätigung
| ID | Ausgangslage | Aktion | Soll | Test | Nutzerweg |
|---|---|---|---|---|---|
| A60 | Bestätigung an, nicht eingestempelt | „Einstempeln“ in der Benachrichtigung um 07:30, Fingerabdruck um 07:31 erfolgreich | Stempel 07:30, Bestätigungsart „Fingerabdruck“ | R, M | N1 |
| A61 | Wie A60 | Angelernten Ausweis anhalten statt Finger | Stempel gespeichert, Bestätigungsart „Ausweis“ | R, M | N1 |
| A62 | Wie A60 | Unbekannte NFC-Karte anhalten | „Unbekannter Ausweis“, kein Stempel, Bildschirm bleibt offen | R, M | N1 |
| A63 | Wie A60 | Abbrechen oder 30 Sek. nichts tun | Kein Stempel, Status unverändert | UI | N1 |
| A64 | Einstellungen | Ausweis anlernen, Karte mit wechselnder UID | Meldung „Ausweis liefert keine feste Kennung, nicht nutzbar“; nichts gespeichert | U, M | N10 |
| A65 | Ausweis angelernt | Datenbank und CSV-Export prüfen | Nur Hash + Name gespeichert, keine Klartext-UID; Karte wurde nicht beschrieben | R | N10 |
| A66 | NFC aus, kein Fingerabdruck eingerichtet | Stempeln | Geräte-PIN wird angeboten; nach PIN Stempel mit Art „PIN“ | M | N1 |
| A67 | Schnellstempeln an, Handy entsperrt, App geschlossen | Ausweis anhalten | Stempel ein bzw. aus, Rückmeldung per Vibration und Toast | M | N1 |

---
