# Von der Idee zum geprüften Pull Request

Ein Repo, ein Claude-Projekt und ein Codex-Cloud-Chat pro Aufgabe. Du übergibst jeweils den Issue- oder PR-Link. Ein zusätzliches ChatGPT-Projekt und ein eigener Server sind optional. GitHub hält Spec, Code und Checks zusammen. Keine eigenen Webhooks, KI-Aufrufe aus Actions, API-Schlüssel oder automatischen Merges.

**Einmal am Original** unter [Settings → General](https://github.com/JulianLeQuack/sdd-template-v4/settings) **Template repository** aktivieren. Vor der ersten Ableitung prüfen, dass alle Dateien auf main liegen.

**Kurzablauf** · Claude fragt nach → du bestätigst das Issue → Codex baut und testet im PR → Claude prüft denselben Stand → du mergst.

## 1 · Repo erstellen

Im Original **Use this template → Create a new repository** wählen, nur den Standardbranch übernehmen und Sichtbarkeit bewusst wählen. Für eigene Ideen empfiehlt sich privat. Prüfe im neuen Repo, dass [.github/workflows/checks.yml](.github/workflows/checks.yml), Dependabot und scripts/check.sh vorhanden sind. Spätere Änderungen am Template kommen nicht automatisch an.

Unter **Settings → General → Features** die Option **Issues** aktivieren. Nach Übernahme auf den Standardbranch erscheinen unter **Issues → New issue** die Formulare [Feature](.github/ISSUE_TEMPLATE/feature.yml) und [Fehler](.github/ISSUE_TEMPLATE/bug.yml). GitHub lädt beim Erstellen eines PRs die [PR-Vorlage](.github/pull_request_template.md). Bei automatisch erstellten PRs die Beschreibung gegebenenfalls von Hand ergänzen.

## 2 · GitHub Free je Repo einrichten

| Wo | Was du prüfst |
| --- | --- |
| Konto des Repo-Inhabers → Billing and licensing → Budgets and alerts | Bei privaten Repos teilen sich alle Projekte das enthaltene Kontingent. Für Actions ein Budget von 0 USD mit **Stop usage** setzen, sofern verfügbar. Ohne verlässliche Kostensperre keine kostenpflichtige Nutzung zulassen. Ein Alarm allein stoppt keine Ausgaben. |
| Settings → Actions → General | Actions aktivieren, GitHub-eigene Actions zulassen. Workflow permissions auf Lesen, PR-Erstellung und -Freigabe durch Actions aus. Externe Fork-Läufe vorab prüfen und genehmigen lassen. Keine Secrets hinterlegen. |
| Settings → Security → Code security (Bezeichnung kann variieren) | Dependency graph, Dependabot alerts und Security updates aktivieren, soweit verfügbar. Die [Konfiguration](.github/dependabot.yml) prüft zusätzlich monatlich Action-Versionen. App-Paketmanager erst nach Stackwahl ergänzen. |
| Ebenfalls Code security | Bei öffentlichen Repos kostenlose Secret Scanning / Push Protection und bei unterstützter Sprache optional CodeQL prüfen. Bei privaten Free-Repos keine kostenpflichtigen Advanced-Security-Produkte oder Trials aktivieren. Nur Testdaten verwenden. |
| Settings → Rules → Rulesets | Bei öffentlichen Free-Repos nach dem ersten Lauf für main PR und den Check **verify** verlangen, Force-Push und Löschen sperren. Solo keine zweite GitHub-Stimme verlangen. Bei privaten Free-Repos die Merge-Regeln selbst prüfen, da Branchschutz dort üblicherweise fehlt. |

**Was läuft?** Jeder PR, auch von Dependabot, startet einen Standard-Linux-Job mit zehn Minuten Zeitlimit. Neue Läufe ersetzen veraltete desselben PRs. Kein zusätzlicher Push-Lauf, keine hochgeladenen Artefakte. Öffentliche Repos nutzen kostenlose Standard-Runner. Bei privaten Repos vorab [Kontingent und Abrechnung](https://docs.github.com/en/billing/concepts/product-billing/github-actions) prüfen. Das YAML allein garantiert keine Kostengrenze.

**Erster Funktionstest** unter Actions → Checks → Run workflow auf main. Im Original prüfen PRs und manuelle Läufe nur Dateien und Shell-Syntax. Im abgeleiteten Repo ist Rot bis zur Einrichtung beabsichtigt. Erst die freigegebene Spec und echte Projektbefehle ersetzen die beiden Sperren. GitHub kann deine fachliche Freigabe nicht überprüfen.

### Tutorial · main mit einem Branch Ruleset schützen

**Aktiviere Require status checks to pass** im öffentlichen Template und in jedem öffentlichen Folgeprojekt. Die Workflow-Dateien werden kopiert, Rulesets musst du pro Repo neu einrichten. Ein Branch Ruleset reicht aus. Eine zusätzliche klassische Branch Protection Rule ist dafür überflüssig.

| GitHub Free | Öffentlich | Privat |
| --- | --- | --- |
| Branch Rulesets und klassische Branch Protection | Kostenlos | Upgrade nötig |
| Erfolgreiche Checks vor dem Merge erzwingen | Ja | Selbst kontrollieren |
| Actions auf Standard-Runnern | Kostenlos | 2.000 Minuten pro Monat je Konto, darüber ggf. kostenpflichtig |
| Dependabot Alerts und Security Updates | Ja | Ja |
| CodeQL über GitHub Code Scanning und Secret Scanning für das ganze Repo | Kostenlos verfügbar | Im persönlichen Free-Tarif nicht enthalten |

Vertrauliche Projekte privat lassen und die Merge-Checkliste in Schritt 7 manuell anwenden.

**1. Ruleset anlegen**

Öffne **Settings → Rules → Rulesets → New ruleset → New branch ruleset**. Erlaube für den empfohlenen Squash-Merge vorher unter **Settings → General → Pull Requests** die Option **Allow squash merging**.

| Einstellung | Empfehlung |
| --- | --- |
| Ruleset name | `Protect main` |
| Enforcement status | Active |
| Bypass list | Leer lassen |
| Target branches → Add target | Include default branch (normalerweise `main`) |
| Restrict creations / Restrict updates | Beide aus |
| Restrict deletions | Ein |
| Require linear history | Ein bei Squash- oder Rebase-Merges |
| Require deployments to succeed / Require signed commits | Beide aus |
| Require a pull request before merging | Ein |
| Require status checks to pass | Ein |
| Block force pushes | Ein |
| Require code scanning results | Vorerst aus |

**2. Pull Requests für Soloentwicklung konfigurieren**

Klappe **Require a pull request before merging** auf.

| Einstellung | Empfehlung |
| --- | --- |
| Required approvals | **0** |
| Dismiss stale pull request approvals | Aus |
| Require review from Code Owners | Aus |
| Require approval of the most recent reviewable push | Aus |
| Require conversation resolution before merging | Ein |

Mit **0** bleibt der PR Pflicht. Du kannst deinen eigenen PR nicht selbst genehmigen. Claudes Abnahme im Chat zählt bei GitHub nicht als Review. Eine vorgeschriebene zweite Stimme könnte dich deshalb blockieren.

**3. Den Pflichtcheck auswählen**

1. Unter **Require status checks to pass → Add checks** nach `verify` suchen. Das ist der Job im Workflow **Checks**. Wenn angeboten, **GitHub Actions** als Quelle wählen.
2. Fehlt der Eintrag, lass den Job zuerst erfolgreich laufen. Im Original genügt der manuelle Funktionstest. Im neuen Projekt erledigst du zunächst Schritte 3 und 4 unten und kehrst nach dem ersten grünen PR-Lauf **vor dem Merge** hierher zurück.
3. **Require branches to be up to date before merging** einschalten. **Do not require status checks on creation** ebenfalls einschalten, falls angeboten.
4. Mit **Create** oder **Save changes** speichern. Prüfe im offenen PR, ob `verify` als **Required** erscheint.

**4. Vor dem Merge prüfen**

| Situation | Ergebnis ohne Bypass |
| --- | --- |
| Direkter Push auf main, Force-Push oder Löschen von main | Blockiert |
| Pflichtcheck läuft, fehlt oder scheitert, etwa bei einem eingebundenen Build | Merge blockiert |
| PR-Branch liegt hinter main | Branch aktualisieren und Checks erneut abwarten |
| Offene Review-Diskussion im PR | Erst klären und als gelöst markieren |
| Alle GitHub-Regeln erfüllt, Claude hat noch nicht zugestimmt | Technisch möglich. Warte auf die Abnahme für den aktuellen SHA. |
| Alle Regeln erfüllt und Claude hat denselben SHA akzeptiert | Du kannst mergen. |

Mehr dazu in der [GitHub-Dokumentation zu Rulesets](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/about-rulesets).

## 3 · Claude fragt nach und plant ein Issue

Erstelle ein Claude-Projekt für das Repo. Beschränke den GitHub-Zugriff auf dieses Projekt. Nutze als Projektanweisung:

> Folge CLAUDE.md. Plane und prüfe auf Deutsch. Stelle zuerst Rückfragen und warte auf meine Antworten. Überlasse die Implementierung Codex.

**Erster Auftrag**

> Ich möchte … für … . Kläre meine Wünsche und entwirf ein Feature-Issue mit Abnahmekriterien. Noch nichts programmieren.

Claude fragt bei Projektstart und wesentlichen Erweiterungen in Runden mit höchstens drei Fragen nach. Entscheide über Ziel, wichtigsten Nutzerweg, Grenzen und offene Produktfragen. Lass dir bestätigte Wünsche und Vorschläge getrennt zeigen.

1. Übernimm den Entwurf unter **Issues → New issue → Feature**. Für Fehler wähle **Fehler** und ergänze Schritte, Umgebung, Ist, Soll und Regressionstest. Ein Issue pro unabhängig abnehmbarer Änderung.
2. Prüfe jede ID. Beispiel für A1 — Bei leerer Liste auf „Speichern“ klicken. Die App zeigt einen Hinweis und legt keinen Eintrag an. Automatisch den leeren Fall testen und zusätzlich den Nutzerweg ausprobieren.
3. Sobald die Anforderungen stimmen, kommentiere selbst **FREIGEGEBEN für die Umsetzung gemäß aktuellem Issue-Text**. Bei fachlichen Änderungen erneut bestätigen. Die Freigabe gilt für den beschriebenen Umfang.

### Was bleibt über Chats hinweg erhalten?

| Ort | Inhalt |
| --- | --- |
| [PROJECT.md](PROJECT.md) | Ziel, Grenzen und bestätigte Grundentscheidungen mit Begründung |
| [SPEC.md](SPEC.md) | Gültiges Verhalten, stabile Kriterien-IDs und Testbefehle |
| [CLAUDE.md](CLAUDE.md) und [AGENTS.md](AGENTS.md) | Rollen für Planung, Review und Umsetzung |
| Issue | Geplante Änderung, Testplan und deine Freigabe |
| PR | Umsetzung, Tests, Befunde und Abnahme |

Aktualisiere den Projektkontext vor jeder Übergabe. Ohne GitHub-Zugriff kopierst du die relevanten Dateien, den Issue-Text samt Freigabe oder den Review-Bericht in den jeweiligen Chat. Halte wichtige Entscheidungen im Repo fest. Neue Chats kennen frühere Gespräche nicht zuverlässig.

## 4 · Codex baut und testet

Wähle in Codex Cloud das Repo und den Standardbranch als Ausgangspunkt. Nutze eine isolierte Umgebung mit Testdaten und nur nötigen Paketquellen. Codex liest AGENTS.md im ausgecheckten Repo. Starte für jedes Feature oder jeden Bug einen eigenen Chat.

> Implementiere Issue #8 gemäß AGENTS.md. Baue und teste in der Cloud. Erstelle einen PR mit Closes #8.

Ersetze die Beispielnummern durch deine eigenen. Codex aktualisiert PROJECT.md und SPEC.md im selben PR wie den Code. Beim ersten App-PR ersetzt Codex auch das absichtlich fehlschlagende Prüfskript durch echte Tests und ggf. einen Build. Prüfe Workflow-Änderungen vor der Ausführung. Fehlen Schreibrechte, übernimm den geprüften Diff auf demselben Feature-Branch.

**Ein Issue, ein PR.** Ein Draft zeigt laufende Arbeit und lässt bereits Checks laufen. Nutze ihn, wenn verfügbar. Sonst genügt ein normaler PR, den du erst nach der Abnahme mergst. Prüfe in der Beschreibung die eigene Zeile `Closes #8` und das Ziel `main` bzw. den Standardbranch. GitHub schließt das verknüpfte Issue beim Merge. Bei reiner Wartung wie Dependabot ist kein künstliches Issue nötig.

Nach dem eigenen Test **Ready for review** wählen. Falls der Pflichtcheck noch fehlt, jetzt unter Settings das Ruleset aus Schritt 2 vervollständigen.

## 5 · Claude prüft unabhängig

Gib Claude den PR-Link, Branch und aktuellen Head-SHA aus dem PR. Ein Snapshot von main enthält die Änderungen noch nicht. Verwende für die Ausführung eine frische Claude-Code-Cloud-Sitzung, sofern im Konto verfügbar.

> Prüfe PR #9 auf [Branch] bei [SHA] gegen Issue #8 nach CLAUDE.md. Baue frisch, starte selbst und teste die Nutzerwege. Liefere den Review-Kommentar.

Halte das Ergebnis **als Kommentar im PR** fest. Kopiere es bei fehlendem Schreibzugriff selbst hinein. Beispiel:

```text
FEHLER · SHA <vollständiger PR-Head>
Build und Tests · bash scripts/check.sh erfolgreich
A1 · Leere Liste speichern → erwartet Hinweis, tatsächlich leerer Eintrag
Schwere · hoch · Beleg <Testausgabe oder Screenshot ohne private Daten>
```

**AKZEPTIERT** gilt nur für den geprüften Commit bei vollständigem Erfolg. **FEHLER** erfordert einen Fix. **BLOCKIERT** bedeutet, dass eine Pflichtprüfung fehlt, etwa wegen Abo-Limit, fehlender VM oder echtem Gerät. Warte auf verfügbares Kontingent oder dokumentiere vereinbarte manuelle Gerätetests selbst. Offene Pflichtprüfungen verhindern die Abnahme. Aktiviere keine kostenpflichtigen Extras.

## 6 · Codex behebt Befunde

Im bisherigen Codex-Chat:

> Behebe die offenen Befunde in PR #9, ergänze Regressionstests und teste erneut. Aktualisiere denselben PR und nenne den neuen SHA.

Bei geändertem Umfang zuerst das Issue klären. Nach jedem neuen Commit, auch nach einem Branch-Update, Schritt 5 wiederholen.

## 7 · Du mergst

- [ ] Issue und Freigabe stimmen mit der Umsetzung überein. Die PR-Beschreibung verknüpft das richtige Issue.
- [ ] Der aktuelle PR-Head entspricht Claudes **AKZEPTIERT**-SHA im PR-Kommentar.
- [ ] **verify** und weitere Pflichtchecks sind grün. Tests und ggf. Build sind wirklich enthalten.
- [ ] Keine offenen Fehler, ungeklärten Diskussionen, unerwarteten Rechte oder Secrets.

Wähle **Squash and merge**, prüfe das geschlossene Issue und lösche den Feature-Branch. Für die nächste Änderung beginne bei Schritt 3.

**Grenzen der Automatisierung** · Formulare, PR-Beschreibung, Kommentare und Issue-Verknüpfung funktionieren mit GitHub Free. Der bestehende Linux-Job prüft zusätzlich die Vorlagendateien auf Vorhandensein und Inhalt ungleich null Bytes. Deine Freigabe, Claudes Abnahme und die Qualität der Tests kontrollierst du selbst. Dafür gibt es keinen zusätzlichen Workflow, Bot oder Webhook.
