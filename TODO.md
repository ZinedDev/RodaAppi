# Offene Aufgaben

Stand: 18.12.2026. Quelle: Sicherheits-Check mit dem Claude-Security-Plugin (Bericht im Projektordner
`sicherheit/rodaappi-scan-2026-12-18/`) und eigene Wünsche.

## Neue Funktionen

### Nutzername ist Pflicht (erledigt am 18.12.2026)
Erledigt: Nach dem Login muss jeder einen eigenen Namen wählen; bei Events steht nur dieser Name.
Alte Vornamen aus dem Google-Konto werden beim Serverstart gelöscht. Regeln: 3 bis 20 Zeichen,
lateinische Buchstaben, Ziffern, Leerzeichen, Punkt, Bindestrich, Unterstrich; jeder Name nur einmal;
keine Schimpfwörter, keine Namen wie Admin/Support/RodaAppi; Namen bekannter Mestres gesperrt;
Titel wie Mestre, Mestra, Contra-Mestre, Grão-Mestre, Mestrando ganz verboten; Änderung höchstens alle 30 Tage.
- [ ] Mestre-Liste ergänzen: `backend/src/main/resources/moderation/mestres-immer-gesperrt.txt`
      und `mestres-mit-titel-gesperrt.txt`.

### Inhalte automatisch prüfen
Erledigt am 18.12.2026: Titel, Beschreibung und Adress-Texte werden beim Anlegen und Ändern geprüft
(Wortlisten in `backend/src/main/resources/moderation/`, Links/Kontaktdaten im Titel, höchstens 2 Links
in der Beschreibung, Großbuchstaben, Zeichen-Wiederholungen).
- [ ] Bilder werden noch nicht geprüft. Die KI-Prüfung (z. B. Claude Haiku, braucht API-Schlüssel und
      Hinweis in den Datenschutzhinweisen) wurde vorerst nicht gewählt.
- [x] "Melden"-Knopf bei Events: Angemeldete Nutzer können fremde Events melden (Grund wählen).
      Nach 3 Meldungen von verschiedenen Personen wird das Event ausgeblendet, der Ersteller bekommt
      eine Benachrichtigung. Bearbeitet er das Event, ist es wieder sichtbar. Höchstens 20 Meldungen pro Tag und Person.
- [ ] Es gibt noch keine Admin-Ansicht für Meldungen (ansehen, endgültig löschen, Nutzer sperren).
      Drei Konten könnten zusammen ein harmloses Event ausblenden.

## Hosting und Prüfungen

- [ ] Render einrichten: Unter `https://rodaappi.onrender.com` läuft noch kein Dienst (Stand 18.12.2026).
      Schritte stehen in der README unter "Hosting" (MongoDB Atlas, Render-Blueprint, Google-Login).
      Danach baut Render bei jedem Push auf `main` automatisch neu.
- [ ] SonarQube-Prüfungen schlagen auf `main` fehl, weil der Schlüssel `SONAR_TOKEN` abgelehnt wird
      (HTTP 403 bei sonarcloud.io). Neuen Schlüssel bei SonarCloud erzeugen und in GitHub unter
      Settings > Secrets eintragen, oder die beiden Sonar-Workflows abschalten.

## Sicherheits-Check vom 18.12.2026

Alle 12 Punkte sind erledigt (Bericht im Projektordner `sicherheit/rodaappi-scan-2026-12-18/`).
Hinweis: Der Schutz gegen gleichzeitige Anfragen (Event- und Bilder-Limit) gilt innerhalb eines Servers.
Läuft die App einmal auf mehreren Servern, müssen diese Limits in der Datenbank abgesichert werden.
