#!/usr/bin/env python3
"""Erzeugt die Ortsdaten (Länder, Regionen, Städte) für das Backend neu.

Quelle: https://github.com/dr5hn/countries-states-cities-database (ODbL v1.0)
Aufruf:  python3 backend/tools/update_geodata.py <pfad/zu/countries+states+cities.json>

Die Quelldatei liegt im Quell-Repository unter json/countries+states+cities.json.
Das Skript schreibt nur Namen und Codes heraus (keine Koordinaten o. Ä.), damit die
Dateien klein bleiben:
  src/main/resources/geodata/countries.json        -> [{"name", "isoCode"}]
  src/main/resources/geodata/countries/<CC>.json   -> {"states": [{"name", "isoCode", "cities": [..]}]}
"""
import json
import pathlib
import re
import sys


def main() -> None:
    if len(sys.argv) != 2:
        sys.exit(__doc__)

    source = json.loads(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8"))
    out_dir = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/geodata"
    country_dir = out_dir / "countries"
    country_dir.mkdir(parents=True, exist_ok=True)
    for old in country_dir.glob("*.json"):
        old.unlink()

    countries = []
    state_count = city_count = 0
    for country in sorted(source, key=lambda c: c["name"]):
        code = country["iso2"]
        if not re.fullmatch(r"[A-Z]{2}", code):
            raise ValueError(f"unexpected country code: {code!r}")
        countries.append({"name": country["name"], "isoCode": code})

        states = []
        for state in sorted(country.get("states", []), key=lambda s: s["name"]):
            cities = sorted({city["name"].strip() for city in state.get("cities", []) if city["name"].strip()})
            states.append({"name": state["name"], "isoCode": state["iso2"], "cities": cities})
            city_count += len(cities)
        state_count += len(states)

        (country_dir / f"{code}.json").write_text(
            json.dumps({"states": states}, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")

    (out_dir / "countries.json").write_text(
        json.dumps(countries, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print(f"{len(countries)} Länder, {state_count} Regionen, {city_count} Städte geschrieben nach {out_dir}")


if __name__ == "__main__":
    main()
