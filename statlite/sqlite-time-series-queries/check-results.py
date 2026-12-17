#!/usr/bin/env python3
"""Check the article's primary storage figures against the selected samples."""
import json
import statistics
from pathlib import Path

results = json.loads(Path(__file__).with_name("storage-results.json").read_text())
expected = {
    "baseline_settled": (11, 503.5, 575.4, 494.3),
    "candidate_settled": (11, 58.1, 64.5, 58.0),
    "baseline_cold": (5, 847.4, 880.7, 752.8),
    "candidate_cold": (5, 250.4, 261.2, 193.6),
}
for name, (count, median, maximum, cpu) in expected.items():
    row = results[name]
    samples = row["samples_ms"]
    checks = {
        "sample count": (len(samples), count),
        "median ms": (round(statistics.median(samples), 1), median),
        "maximum ms": (round(max(samples), 1), maximum),
        "CPU ms per query": (round(row["cpu_ms_per_query"], 1), cpu),
        "point count": (row["points"], 361),
    }
    for label, (actual, wanted) in checks.items():
        if actual != wanted:
            raise SystemExit(f"{name}: {label} is {actual}, expected {wanted}")
if len({results[name]["sha256"] for name in expected}) != 1:
    raise SystemExit("Recorded output checksums do not match")
print("Primary storage figures and recorded checksum parity verified.")
