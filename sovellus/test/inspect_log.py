"""Summarize a phone CSV in file order, without printing speech or script text."""
import csv
import sys
from collections import defaultdict, Counter


def inspect(rows):
    by_id = defaultdict(list)
    for n, r in enumerate(rows):
        if r["kierros"]:
            by_id[r["istunto"], r["kierros"]].append((n, r))

    for n, r in enumerate(rows):
        kind = r["tyyppi"]
        if kind == "aikakatkaisu":
            events = by_id[r["istunto"], r["kierros"]]
            finished = [(i, e) for i, e in events if e["tunnistus_valmis_ms"] and e["tyyppi"] != "Piirto"]
            order = "ei tulosta"
            if finished:
                i, e = finished[0]
                when = int(r["unix_ms"]) - int(r["istunto"])
                order = ("tulos kirjattiin ensin" if i < n else
                         "työ valmis ennen hälytystä" if int(e["tunnistus_valmis_ms"]) < when else
                         "hälytys ennen valmistumista tai sama ms")
            yield (n + 2, kind, r["kierros"], order, [(i + 2, e["tyyppi"]) for i, e in events])
        elif kind == "jumiutuminen":
            at = int(r["unix_ms"])
            recent = Counter(e["tyyppi"] for e in rows[:n] if e["istunto"] == r["istunto"]
                             and 0 <= at - int(e["unix_ms"]) <= 3100)
            yield (n + 2, kind, r["tila"], r["uusi_rivi"], dict(recent))
        elif kind in {"Lopetuspyyntö", "Istunto taustalle", "Tallennusvirhe", "Tallennus päättyi", "Videon tarkistus"}:
            yield (n + 2, kind, r["unix_ms"], r["tila"])


if __name__ == "__main__":
    with open(sys.argv[1], encoding="utf-8-sig", newline="") as src:
        for record in inspect(list(csv.DictReader(src))):
            print(*record)
