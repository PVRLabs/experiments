"""Recalculate the Task Tracker and standalone demo figures with Python 3.8+."""
import json
from pathlib import Path
from statistics import median, quantiles


def read(name):
    return json.loads((Path(__file__).parent / "measurements" / name).read_text())


def p95(values):
    return quantiles(values, n=100, method="inclusive")[94]


def difference(label, before, after):
    delta = after - before
    print(f"{label}: {delta / 1024:+.1f} MiB ({100 * delta / before:+.1f}%)")


loaded = {}
for variant in "ABC":
    runs = [read(f"{variant}-{i}.json") for i in (1, 2, 3)]
    rss = [median(run["loaded_rss_kib"]) for run in runs]
    loaded[variant] = median(rss)
    print(variant, "loaded MiB per run", [round(x / 1024, 1) for x in rss])
    print(f"  median loaded {loaded[variant] / 1024:.1f} MiB")
    print(f"  median idle {median(r['idle_rss_kib'] for r in runs) / 1024:.1f} MiB")
    for metric in ("startup_ms", "idle_cpu_pct", "loaded_cpu_pct"):
        print(" ", metric, round(median(r[metric] for r in runs), 2))
    for method in ("read", "write"):
        samples = [r["latencies_ms"][method] for r in runs]
        print(" ", method, "median/p95 ms", *(round(median(f(s) for s in samples), 2)
                                                for f in (median, p95)))
    diag = read(f"{variant}-diagnostics.json")
    print(" ", {k: diag[k] for k in ("idle_heap_kib", "loaded_heap_kib", "classes", "auth_classes")})

difference("B minus A", loaded["A"], loaded["B"])
difference("C minus B", loaded["B"], loaded["C"])
diag = read("C-diagnostics.json")
print("Contention", diag["contention"])
for name, values in [("login", diag["login_ms"]), ("bcrypt", read("bcrypt-ms.json"))]:
    print(f"{name} median/p95 ms: {median(values):.1f}/{p95(values):.1f}")

demo = read("standalone-kib.json")
plain, adapter = median(demo["plain_jex"]), median(demo["adapter_demo"])
print(f"Plain Jex {plain / 1024:.1f} MiB, standalone demo {adapter / 1024:.1f} MiB")
difference("Standalone demo minus plain Jex", plain, adapter)
