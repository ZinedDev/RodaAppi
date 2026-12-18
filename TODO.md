# Offene Aufgaben

Stand: 18.12.2026. Quelle: Sicherheits-Check mit dem Claude-Security-Plugin (Bericht im Projektordner
`sicherheit/rodaappi-scan-2026-12-18/`) und eigene Wünsche.

## Neue Funktionen

### Nutzername ist Pflicht (noch zu besprechen)
- Wer sich über Google (oder GitHub) anmeldet, muss danach einen eigenen Nutzernamen eingeben.
- Bei Events wird nur dieser Nutzername angezeigt, keine Daten aus dem Google-Konto.
  (Seit dem 18.12.2026 wird bei Events gar kein Name mehr angezeigt, bis es den Nutzernamen gibt.)
- Der Name muss gültig sein. **Wie die Prüfung aussehen soll, besprechen wir noch im Einzelnen**
  (z. B. Länge, erlaubte Zeichen, schon vergeben, keine Beleidigungen).
- Dabei auch aufräumen: Der Vorname aus dem Google-Konto wird noch beim Nutzer (`AppUser.username`)
  und beim Event (`CapoEvent.creatorName`) gespeichert, aber nicht mehr angezeigt. Wenn es den
  Nutzernamen gibt, diese Daten nicht mehr speichern und vorhandene löschen.

### Inhalte automatisch prüfen (noch zu planen)
- Titel, Beschreibung und Bilder von Events sollen automatisch geprüft werden, damit nichts
  Anstößiges erscheint und die App nicht für fremde Zwecke (z. B. Werbung, Spam) benutzt wird.
- Ansatz und Werkzeug sind noch offen.

## Hosting und Prüfungen

- [ ] Render einrichten: Unter `https://rodaappi.onrender.com` läuft noch kein Dienst (Stand 18.12.2026).
      Schritte stehen in der README unter "Hosting" (MongoDB Atlas, Render-Blueprint, Google-Login).
      Danach baut Render bei jedem Push auf `main` automatisch neu.
- [ ] SonarQube-Prüfungen schlagen auf `main` fehl, weil der Schlüssel `SONAR_TOKEN` abgelehnt wird
      (HTTP 403 bei sonarcloud.io). Neuen Schlüssel bei SonarCloud erzeugen und in GitHub unter
      Settings > Secrets eintragen, oder die beiden Sonar-Workflows abschalten.

## Restliche Punkte aus dem Sicherheits-Check

Erledigt am 18.12.2026:
- Google-Konto-Nummer und Google-Vorname werden nicht mehr öffentlich mitgeschickt (Punkt 3).
- Limit von 2 Rodas und 1 Workshop pro Person lässt sich nicht mehr umgehen (Punkte 2 und 11).
  Hinweis: Der Schutz gegen gleichzeitige Anfragen gilt innerhalb eines Servers. Läuft die App
  einmal auf mehreren Servern, muss das Limit in der Datenbank abgesichert werden.

Noch offen (alles Schutz gegen Überlastung oder Zumüllen durch Absicht):
- [ ] Größe von Anfragen begrenzen, z. B. 64 KB (Punkt 1, Suche und Event anlegen/ändern).
- [ ] Sitzungen ohne Login nicht 14 Tage im Speicher halten (Punkt 5, `application.properties`).
- [ ] Event-Liste `GET /api/capoevent` seitenweise ausliefern (Punkt 7).
- [ ] Suche: Filtern und Sortieren in der Datenbank statt der ersten 5000 Events (Punkt 8).
- [ ] Bilder-Limit beim gleichzeitigen Hochladen absichern (Punkt 4) und den gemeinsamen
      Bilder-Speicher vor wenigen Konten schützen (Punkt 10).
- [ ] Benachrichtigungen pro Person begrenzen (Punkt 6) und "alle gelesen" mit einem
      Datenbank-Befehl erledigen (Punkt 9).
- [ ] Aufräum-Job in kleinen Schritten und mit Fehlerschutz pro Schritt (Punkt 12).
