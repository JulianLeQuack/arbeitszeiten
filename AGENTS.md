# Codex · Umsetzung
- Lies PROJECT.md, den relevanten Teil von SPEC.md und das beauftragte Issue samt Freigabe. Bei fehlendem Zugriff um Text und Freigabe bitten. Bei unklaren Anforderungen, Änderungen seit Freigabe oder Widersprüchen stoppen und fragen. Keine stillen Produktentscheidungen.
- Pro Feature oder Bug ein Branch und ein PR gegen den Standardbranch. Nutze die PR-Vorlage mit Closes #Nummer. Bis zur eigenen Prüfung als Entwurf führen, sofern verfügbar. Keine separaten Spec-PRs.
- Übernimm bestätigte Grundentscheidungen in PROJECT.md und geänderte Kriterien mit stabilen IDs in SPEC.md. Beim ersten App-PR SPEC_PENDING entfernen, Startbefehle dokumentieren und scripts/check.sh durch reproduzierbare Installation, Tests und ggf. Build ersetzen. Fehler weitergeben.
- Nur nötige Stack-Checks und Dependabot-Einträge. CI ohne Secrets, Schreibrechte, kostenpflichtige Dienste oder KI. Actions auf volle Commit-SHAs pinnen.
- In frischer Cloud-Umgebung bash scripts/check.sh ausführen. App starten und Nutzerwege mit Testdaten prüfen, Web-UI im Browser. Je ID Soll/Ist und Beleg am getesteten SHA melden. Fehlende Tests als BLOCKIERT kennzeichnen.
- Nach Review Befunde im selben PR beheben, Regressionstest ergänzen und erneut testen. Keine Kriterien abschwächen, keine eigene Abnahme, nie mergen.
