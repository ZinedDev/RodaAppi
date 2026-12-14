// Ergänzt den Vorschau-Build (npm run build:demo) in dist-demo:
// - geodata.json: alle Länder mit Regionen und Städten aus dem Backend, ein Land pro Zeile
// - index.html: Titel und Beschreibung für die Vorschau-Seite
import {readFileSync, writeFileSync} from "node:fs";
import {dirname, join} from "node:path";
import {fileURLToPath} from "node:url";

const frontend = join(dirname(fileURLToPath(import.meta.url)), "..");
const geodata = join(frontend, "..", "backend", "src", "main", "resources", "geodata");
const out = join(frontend, "dist-demo");

const countries = JSON.parse(readFileSync(join(geodata, "countries.json"), "utf8"));
const lines = countries.map((country) => {
    const {states} = JSON.parse(readFileSync(join(geodata, "countries", country.isoCode + ".json"), "utf8"));
    return JSON.stringify({name: country.name, isoCode: country.isoCode, states});
});
writeFileSync(join(out, "geodata.json"), "[\n" + lines.join(",\n") + "\n]\n");

const description = "Vorschau der Web-App RodaAppi mit Beispiel-Daten. Man sucht Capoeira-Events, Workshops und Rodas nach Land, Region, Stadt und Datum, "
    + "kann sich zum Schein anmelden, Events anlegen und als Favorit merken. Dunkles oder helles Layout mit Kacheln; nichts wird gespeichert.";
const indexPath = join(out, "index.html");
const html = readFileSync(indexPath, "utf8")
    .replace(/\s*<link rel="icon"[^>]*>/, "")
    .replace(/<title>.*?<\/title>/s, `<title>RodaAppi Vorschau</title>\n    <meta name="claude:search" content="${description}">`);
writeFileSync(indexPath, html);
console.log(`dist-demo ergänzt: ${countries.length} Länder in geodata.json`);
