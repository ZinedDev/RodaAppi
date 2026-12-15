# RodaAppi

Kleine Web-App, um Capoeira-Events, Workshops und Rodas nach Land, Region, Stadt und Datum zu finden.
Wer sich anmeldet, kann eigene Events eintragen und Events als Favoriten merken.

- **Backend:** Java 25, Spring Boot 4, MongoDB (`backend/`)
- **Frontend:** React 19, Vite, Tailwind (`frontend/`)
- **Login:** Google (live) und GitHub (praktisch beim Entwickeln)
- **Orts-Daten:** liegen als Dateien im Projekt (`backend/src/main/resources/geodata/`), kein fremder Dienst nötig

## Lokal starten

Voraussetzung: Java 25, Node 22 und eine MongoDB auf `localhost:27017`
(zum Beispiel mit `docker run -d -p 27017:27017 mongo:7`).

```bash
# Terminal 1: Backend auf http://localhost:8080
cd backend
mvn spring-boot:run

# Terminal 2: Frontend auf http://localhost:5173
cd frontend
npm install
npm run dev
```

Ohne weitere Einstellungen läuft alles außer dem Login. Für den Login braucht das Backend
die Zugangsdaten eines Anbieters als Umgebungsvariablen (in IntelliJ: Run Configuration > Environment variables).

### Vorschau ohne Server

`npm run build:demo` im Ordner `frontend` baut eine Vorschau nach `frontend/dist-demo`. Sie läuft ganz ohne Backend
mit Beispiel-Daten, der Login wird nur nachgespielt und nichts wird gespeichert. Gedacht zum Anschauen und für die Arbeit an der Optik.

## Einstellungen (Umgebungsvariablen)

Geheime Werte stehen nie im Code. Die App liest sie beim Start aus der Umgebung.

| Variable | Wofür | Ohne Angabe |
|---|---|---|
| `MONGODB_URI` | Adresse der Datenbank (Atlas: `mongodb+srv://...`) | lokale MongoDB |
| `GOOGLE_ID`, `GOOGLE_SECRET` | Google-Login | Google-Login ist aus |
| `GITHUB_ID`, `GITHUB_SECRET` | GitHub-Login | GitHub-Login ist aus |
| `APP_FRONTEND_URL` | Wohin nach dem Login weitergeleitet wird | `http://localhost:5173` (im Container: `/`) |
| `PORT` | Port des Servers (setzt der Hoster selbst) | `8080` |

Die Rücksprung-Adresse (Redirect URI), die beim Login-Anbieter eingetragen werden muss:

- Google: `<Adresse der App>/login/oauth2/code/google`
- GitHub: `<Adresse der App>/login/oauth2/code/github`

Lokal ist `<Adresse der App>` gleich `http://localhost:8080`.

## Online stellen

Die App läuft als **ein** Container: Das Backend liefert das fertige Frontend gleich mit aus.
Der `Dockerfile` im Hauptordner baut alles, `render.yaml` beschreibt den Dienst für Render.

1. **Datenbank:** Bei [MongoDB Atlas](https://www.mongodb.com/atlas) einen kostenlosen Cluster (M0) in Frankfurt anlegen,
   einen Datenbank-Nutzer mit Passwort erstellen und unter *Network Access* den Zugriff von überall (`0.0.0.0/0`) erlauben
   (Render hat im Gratis-Tarif keine feste Adresse). Die Verbindungs-Adresse (`mongodb+srv://...`) kopieren
   und hinter dem Schrägstrich den Datenbank-Namen ergänzen, zum Beispiel `.../rodaappi?retryWrites=true`.
2. **Hosting:** Bei [Render](https://render.com) mit GitHub anmelden, *New > Blueprint* wählen und dieses Repository auswählen.
   Render fragt dann einmal nach `MONGODB_URI`, `GOOGLE_ID` und `GOOGLE_SECRET`. Die Google-Werte können zunächst
   leer bleiben und später unter *Environment* nachgetragen werden. Danach steht die Adresse der App fest (`https://<name>.onrender.com`).
3. **Google-Login:** In der [Google Cloud Console](https://console.cloud.google.com/auth/clients) ein Projekt anlegen,
   die App einmal registrieren (Name, Kontakt-Mail, Zielgruppe *Extern*) und einen Client vom Typ *Webanwendung* erstellen.
   Als *Autorisierte Weiterleitungs-URI* `https://<name>.onrender.com/login/oauth2/code/google` eintragen.
   Client-ID und Client-Secret bei Render als `GOOGLE_ID` und `GOOGLE_SECRET` eintragen. Das Secret zeigt Google nur einmal an.
   Zum Schluss die App in der Google-Konsole von *Test* auf *In Produktion* stellen, sonst können sich nur eingetragene Test-Nutzer anmelden.
4. **Prüfen:** `https://<name>.onrender.com/api/health` muss `{"status":"ok"}` zeigen.

Im Gratis-Tarif schläft der Server nach 15 Minuten ohne Besuch ein. Der erste Aufruf danach dauert etwa eine Minute,
und angemeldete Nutzer müssen sich danach neu anmelden.

Lokal lässt sich der Container so testen:

```bash
docker build -t rodaappi .
docker run -p 8080:8080 -e MONGODB_URI=mongodb://host.docker.internal:27017/rodaappi rodaappi
```

## Automatische Prüfungen (GitHub Actions)

| Datei in `.github/workflows/` | Läuft bei | Was passiert |
|---|---|---|
| `maven.yml` | jedem Push | Backend bauen und alle Tests ausführen |
| `frontend.yml` | jedem Push | Frontend: Pakete installieren, Lint, Build |
| `build-backend.yml` | Push auf `main`, Pull Requests | Backend-Tests und Code-Analyse bei SonarCloud |
| `build-frontend.yml` | Push auf `main`, Pull Requests | Frontend-Code-Analyse bei SonarCloud |

Lokal dieselben Prüfungen: `mvn verify` im Ordner `backend`, `npm run lint` und `npm run build` im Ordner `frontend`.

## Sicherheit in Kürze

- Wer ein Event ändern, löschen oder merken darf, entscheidet allein der Server anhand des Logins.
- Alles unter `/api` ist gesperrt, solange es nicht ausdrücklich freigegeben ist.
- Schreibende Anfragen brauchen ein CSRF-Token (Cookie `XSRF-TOKEN`, Header `X-XSRF-TOKEN`; axios macht das automatisch).
- Eingaben werden geprüft und begrenzt (Längen, Anzahl Termine).
- Pro Nutzer gleichzeitig höchstens 2 Rodas (einzeln oder als Serie) und 1 Workshop.
- Bilder werden hochgeladen, fremde Bild-Links gibt es nicht. Der Browser verkleinert jedes Bild vorher
  (groß höchstens 300 KB, klein für die Kacheln höchstens 100 KB). Der Server nimmt nur JPEG an,
  höchstens 10 Bilder pro Nutzer und 1000 insgesamt, und löscht Bilder ohne Event nach einem Tag.
- Von Google wird nur die Konto-ID und der Name gelesen, keine E-Mail-Adresse.

## Arbeitsweise

Entwickelt wird auf dem Branch `dev`. `main` ist der Stand, der online ist.

## Lizenzen

Die Orts-Daten stammen aus der [Countries States Cities Database](https://github.com/dr5hn/countries-states-cities-database)
(ODbL 1.0), Details in `backend/src/main/resources/geodata/NOTICE.md`.
