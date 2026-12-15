from pathlib import Path
from statistics import median
import csv

cases = {}
with open("results") as source:
    for case, end, duration, shown, old, new, kind, text in csv.reader(source, delimiter=";"):
        cases.setdefault(case, []).append((float(shown), int(old), int(new)))
for case in ("normal", "stereo", "fast", "word", "line", "repeat", "pause", "jump", "long"):
    rows = cases[case]
    ends = list(map(int, Path(case + ".ends").read_text().split()))
    changes = [(ms, old, new) for ms, old, new in rows if old != new]
    assert rows[-1][2] == len(ends), case
    assert all(0 < new - old <= (7 if case == "jump" else 2) for _, old, new in changes), case
    if case == "pause":
        assert not any(ends[1] + 400 < ms < ends[1] + 3000 for ms, _, _ in changes)
    if case == "jump":
        assert any(old <= 2 and new >= 8 for _, old, new in changes)
    delays = [ms - ends[new-2] for ms, _, new in changes if ends[new-2] >= 0]
    print(case, "changes", len(changes), "median ms", round(median(delays), 1),
          "within ±300 ms", sum(abs(x) < 300 for x in delays), "/", len(delays))

for case in ('silence', 'unrelated'):
    assert cases[case] and all(old == new == 1 for _, old, new in cases[case]), case
    print(case, 'no line changes')
