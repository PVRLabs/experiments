# Django and Gunicorn on a local 512 MiB VM

At 20 requests per second, Django instrumentation added 3.71 MiB (5.40%)
of median PSS. Enabling StatLite added another 13.93 MiB (19.26%).
Together they added 17.64 MiB (25.70%) over baseline.

|Metric|Baseline A|Instrumented B|With StatLite C|
|---|---:|---:|---:|
|Idle application PSS (MiB)|64.26|67.77|68.56|
|Peak application PSS (MiB)|68.67|72.43|73.28|
|Combined median PSS (MiB)|68.62|72.33|86.26|
|Average combined CPU (%)|2.66|2.96|3.02|
|Requests/s|20.00|20.00|20.00|
|Client p99 (ms)|6.56|6.24|6.32|
|VM median used (MiB)|168.08|171.16|175.92|
|Unexpected HTTP errors|0|0|0|

## Check the evidence without a VM

Use Python 3.11 or later from this directory. Compare the output with
[all six runs](evidence/runs.csv), the [summary](evidence/summary.md)
and the [timeline](evidence/demo.md). The reported transport failure is
expected in the recorded demonstration.

```sh
python3 analyze.py evidence/bench.json --csv
python3 analyze.py evidence/bench.json
python3 verify.py evidence/demo.json
```

[Benchmark samples](evidence/bench.json) use zero-based run IDs in ABCCBA
order. The CSV order starts at one. Memory columns use MiB unless marked
otherwise. [Demo evidence](evidence/demo.json) includes workload results,
worker samples, the TERM timestamp, interval counts and final poll status.
Both archives key records by phase or run. Keys ending in raw retain exporter
status and histogram counts, original payload size and file sizes. Directory
IDs replace temporary paths. The repeat record checks scrape isolation.

## Environment

Run from this directory on an Intel Mac with Lima 2.2.0, Go 1.27.4, Python
3.15.0 and playwright-cli with a browser. The pinned image uses VZ and
plain mode. No guest mounts, container runtime or public listeners are needed.
The measured build was StatLite v0.11.2-dev at
[the public commit](https://github.com/PVRLabs/statlite/commit/a5be461c7bb53c9c653f461828ecf9a90eec6fce).
The [v0.11.1 guide](https://github.com/PVRLabs/statlite/blob/v0.11.1/docs/targets/django.md)
and Django collector match this setup. That release is a functional alternative
for the demo. Its footprint was not measured. Use the pinned source below
for comparisons. The guest ran Debian 13.8 with Python 3.13.5, Django 5.2.8,
Gunicorn 23.0.0 (two gthread workers with two threads each), django-prometheus
2.4.1 and prometheus_client 0.23.1. [Dependencies](requirements.txt) include
transitive pins. One native x86-64 vCPU, 512 MiB configured (462.8 MiB
visible) and zero swap approximate a small VPS without provider variability.

## Reproduction

Run these commands from this directory with a fresh VM name as shown.
Confirm one CPU, zero swap and the expected guest memory before traffic.
Guest package updates can change the kernel or interpreter.

```sh
git clone https://github.com/PVRLabs/statlite.git statlite-source
git -C statlite-source checkout --detach a5be461c7bb53c9c653f461828ecf9a90eec6fce
GOOS=linux GOARCH=amd64 CGO_ENABLED=0 go -C statlite-source build -o ../djstat ./cmd/statlite
vm=statlite-django-experiment
limactl start --name="$vm" lima.yaml
limactl copy requirements.txt "$vm:requirements.txt"
ssh -F "$HOME/.lima/$vm/ssh.config" "lima-$vm" 'set -e
sudo apt-get update
sudo apt-get install -y python3-venv
python3 -m venv django-experiment-venv
django-experiment-venv/bin/pip install -r requirements.txt
python3 --version
free -k
nproc'
sh stage.sh
python3 run.py pilot-new
python3 run.py bench-new
python3 analyze.py bench-new
python3 run.py demo-new
python3 verify.py demo-new
limactl stop "$vm"
```

Choose unused suffixes for fresh results. Use ports 18000 and 29091 on the
host. Keep both ports free.
Fresh run files go under results/raw. The runner owns the SSH forwards and closes the guest supervisor on EOF.
Temporary histories and metric files stay in separate guest temporary
directories until cleanup. After saving evidence, delete only a disposable
instance with `limactl delete statlite-django-experiment`. The temporary clone in statlite-source and host build
at ./djstat can then be removed.

## Protocol

One readiness GET precedes idle. The pilot uses 3/3/12 seconds. Full runs use
30/30/120 seconds for idle, warm-up and measurement. A host scheduler submits
one GET every 50 ms to eight available threads, opening a fresh connection
per request. Four in five requests use /ok and one reads a seeded SQLite row.
Client latency includes the SSH path and starts when a thread begins work.
RPS includes the final drain. The exporter stays inside the VM. B gets one
inspection after measurement. C uses the guide's 30-second interval.

Each JSON phase records Unix seconds, samples and ordered [route, status,
worker PID, milliseconds] rows. Samples contain [PSS MiB, RSS MiB, cumulative
CPU seconds] for master plus all workers and separately for StatLite. The
master includes listener threads. RSS double counts shared pages. CPU uses
tick differences divided by elapsed guest time, as percent of one core.
VM busy includes everything except idle ticks. VM memory is MemTotal minus
MemAvailable, including observer and SSH costs. One-second sampling can miss
brief peaks. Idle is median after readiness. Percentiles use nearest rank.
Configuration columns average two run statistics, including the two sampled
maxima. Raw exporter files record decoded bytes and logical/allocated file
bytes. Absent components contribute zero.

The demonstration seeds each route once before monitoring to establish
status baselines. Consecutive exporter reads test scrape isolation.
Ten-second demo polling fits six polls per minute into a short history.
One quarter of slowdown requests sleep 150 ms. Errors replace 10% with
explicit 500 and another 1% with unmatched URLs. A single worker receives TERM
between phases. The master remains in service. Playwright captures the dashboard with a fixed one-hour range. Times in
JSON are epoch seconds. Capture files use UTC. Browser labels use host time.

## Recorded observations, 22 December 2026 UTC

The [timeline](evidence/demo.md) uses host phase times. The down row carries the last known counters
and has no latency. PID headers cover named routes only. Phase boundaries
use host time, with the guest about 0.15 seconds ahead around replacement.

All 14,400 measured requests returned 200. No benchmark failures occurred.
All pilots held 20 RPS within 0.02 with under 5% VM busy. No OOM kills, swap or paging to swap appeared.
A is baseline, B adds instrumentation and C adds StatLite. Median combined
PSS rose 3.71 MiB with instrumentation and another 13.93 MiB with polling.
StatLite itself accounted for 13.10 MiB. The remaining roughly 0.83 MiB
corresponds to increased application PSS, potentially including scrape work.
The highest sampled complete VM use was 176.51 MiB. Process CPU rose about
0.36 percentage points overall. StatLite CPU was near tick resolution
(0 and 0.02 CPU seconds in 120 seconds). Two repetitions and overlapping
p99 ranges leave latency and small CPU differences inconclusive.

[Recovery](screenshots/recovery.png) at 02:30:55 shows interval means
rising from about 0.33 to 38 ms and recovering. The [full dashboard](screenshots/stable.png)
at 02:34:55 includes the first failed poll because capture overlapped shutdown.
[Failure](screenshots/down.png) at 02:35:35 shows the later state.
All times here are UTC. The dashboard uses Pacific time. The API recorded
four consecutive connection refusals at 02:35:20. The later screenshot shows five. The slowdown demonstrates detection
only. Averages cannot provide percentiles, tracing or query profiles.

Two scrapes left all five seed responses unchanged. At each live boundary
the outer histogram and aggregate exporter matched completed traffic across
both workers. StatLite recorded 12 exact 404s, 12 total 4xx and 120 5xx
after seeding. Master 1484 retained worker 1487 and replaced 1486 with 1600
by the next one-second sample.
The first GET after TERM closed without a
response. The remaining 1,199 requests completed. Raw totals rose from 6,005 to 7,204 in the same directory with
six populated intervals. Collection continuity therefore coexisted with a
client failure. Of 8,400 attempts, 8,399 completed. StatLite recorded 8,237
after seeding. The last successful poll at 02:34:40.694 preceded shutdown
by about eight seconds, leaving 162 completions outside the observed deltas.

Successful scrapes cannot establish worker health or external availability.
This multiprocess dashboard lacks worker restart identity, process CPU and
Python heap. OS measurements came from procfs. A deployment reset can go
unnoticed if counters regrow between polls. Logical files grew from 256 to
384 KiB after one replacement. Long-term accumulation remains an optional follow-up. Two runs per configuration cannot establish statistical significance.
This modest load was not a capacity test. Local Lima results cannot predict commercial VPS
performance or capacity at higher loads.

Dashboard screenshots show [StatLite](https://github.com/PVRLabs/statlite). Third-party software retains its own licenses.
