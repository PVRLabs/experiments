"""Summarize reported run values at their published precision."""
import csv
from pathlib import Path
from statistics import median

with Path(__file__).with_name("runs.csv").open(newline="") as source:
    runs = list(csv.DictReader(source))
if len(runs) != 9 or len({r["run"] for r in runs}) != 9:
    raise ValueError("Expected nine distinct runs")

for guest in ("Alpine", "Debian", "Ubuntu"):
    rows = [r for r in runs if r["guest"] == guest]
    if len(rows) != 3:
        raise ValueError(guest)
    for row in rows:
        if not 0 <= float(row["low_mib"]) <= float(row["load_mib"]) <= float(row["total_mib"]):
            raise ValueError(row["run"])
    print(guest)
    for field in list(rows[0])[2:]:
        values = [float(row[field]) for row in rows]
        print(f"  {field:24} median {median(values):7.2f}  range {min(values):.2f} to {max(values):.2f}")
