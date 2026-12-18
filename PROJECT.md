# Arbeitszeiten

Private Zeitkontrolle für Julian in der bayerischen Metall- und Elektroindustrie.
Die App ergänzt die Erfassung des Arbeitgebers. Sie ersetzt weder die offizielle
Buchung noch eine rechtliche Prüfung der Arbeitszeit.

## Entscheidungen aus [Issue #1](https://github.com/JulianLeQuack/arbeitszeiten/issues/1)

- Ein Arbeitgeber, ein lokales Profil auf Android ab 8.0. Keine Konten, Netzberechtigung, Werbung, Analyse, Standorterkennung oder Synchronisierung.
- Kotlin, Compose Material 3, MVVM und Hilt trennen Bedienung und Berechnung. Die Rechenregeln im Modul `:core:domain` laufen auf der JVM ohne Android.
- Room speichert den Zustand als versionierbaren Datensatz, damit ein Import ihn atomar ersetzen kann. DataStore hält die gerätegebundene Ordnerwahl und die Liste der automatisch erzeugten Sicherungen.
- Live-Stempel werden standardmäßig bestätigt. Das Gerät prüft Biometrie oder Gerätesperre. NFC vergleicht die Kennung mit einem gesalzenen Hash. Die Kennung kann kopierbar sein und ist kein Identitätsnachweis.
- Die Pauschale von 45 Minuten gilt vor Ort einmal pro Tag. Manuelle Pausen ersetzen sie. Im Homeoffice zählen die eingegebenen Pausen. Warnungen beziehen sich auf die Zeit seit der ersten Ankunft.
- Tarifversionen erhalten frühere Sollzeiten. Ausgangswerte sind 35 Wochenstunden, 30 Urlaubstage ohne Übertrag und ±240 Stunden Gleitzeit. Arbeitsort ist standardmäßig München. Die Werte sind mit dem eigenen Vertrag abzugleichen.
- Deutsch, Montag als Wochenbeginn, minutengenaue Berechnung mit Zeitversatz. Verteilung per privatem APK. Signierschlüssel bleiben außerhalb des Projekts. CI erzeugt ausschließlich Debug-Builds.

Die vollständigen Kriterien und Nutzerwege stehen in [SPEC.md](SPEC.md).
