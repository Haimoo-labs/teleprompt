"""Summarize an exported telemetry file locally. Keep external word timings separate."""
import csv
from collections import defaultdict
from math import ceil
from statistics import median
import sys


def summarize(events, reference):
    results = defaultdict(list)
    accepted = {}
    movement = {}
    for row in events:
        key = (row["otto"], row["sana"])
        t = int(row["uptime_ms"])
        case = (row["kieli"], "kuvaus" if row["kuvaus"] == "true" else "harjoitus")
        name = row["tapahtuma"]
        if name in ("osuma", "kiinniotto"):
            accepted[key] = t
            if key in reference:
                results[case + ("sanan_loppu_osuma",)].append(t - reference[key])
        elif name == "liike" and key in accepted:
            movement[key] = t
            results[case + ("osuma_liike",)].append(t - accepted.pop(key))
        elif name == "pysähdys" and key in movement:
            results[case + ("liike_pysähdys",)].append(t - movement.pop(key))
        elif name == "sanan_loppuarvio":
            results[case + ("moottorin_arvio_osuma",)].append(int(row["viive_ms"]))
    for case, values in sorted(results.items()):
        values.sort()
        yield (*case, len(values), median(values), values[ceil(0.95 * len(values)) - 1], values[-1])


if __name__ == "__main__":
    if len(sys.argv) not in (2, 3):
        raise SystemExit("python3 latency.py mittaus.csv [sanojen_loput.csv]")
    reference = {}
    if len(sys.argv) == 3:
        with open(sys.argv[2], encoding="utf-8-sig") as source:
            for row in csv.DictReader(source):
                reference[row["otto"], row["sana"]] = int(row["loppu_ms"])
    with open(sys.argv[1], encoding="utf-8-sig") as source:
        output = csv.writer(sys.stdout)
        output.writerow(["kieli", "tila", "väli", "n", "mediaani_ms", "p95_ms", "maksimi_ms"])
        output.writerows(summarize(csv.DictReader(source), reference))
