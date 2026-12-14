# Ortsdaten (Länder, Regionen, Städte)

Die Dateien in diesem Ordner sind ein Auszug (nur Namen und Codes) aus der
**Countries States Cities Database** von Darshan Gada und Mitwirkenden:
https://github.com/dr5hn/countries-states-cities-database

- Lizenz: Open Database License (ODbL) v1.0, https://opendatacommons.org/licenses/odbl/1-0/
- Stand des Auszugs: Commit 62e984f34498607f9e9d2f529ee92be28e3d13c7 vom 14.12.2026
- Der Auszug steht ebenfalls unter der ODbL v1.0.
- Die Quelle enthält Daten weiterer Anbieter, u. a. GeoNames (CC BY 4.0),
  OpenStreetMap (ODbL 1.0) und Wikidata (CC0). Die vollständige Liste steht im
  Quell-Repository unter `.github/licenses/SOURCES.txt`.

Neu erzeugen: `python3 backend/tools/update_geodata.py <countries+states+cities.json>`
