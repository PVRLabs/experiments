# Monitoring a full-stack Blood Web application with StatLite

Can a Blood application report useful metrics without a dedicated monitoring
library? We added a [small HTTP endpoint](metrics.patch) to a copy of Blood Web’s
[full-stack Todo example](https://github.com/anomalyco/blood-web/tree/e93683628cf707a47264ca13e3ffe94f2727557e/examples/fullstack-todo).
The server already handled SQLite writes and rendered HTML. Unmodified
[StatLite v0.11.3](https://github.com/PVRLabs/statlite/releases/tag/v0.11.3)
read the endpoint using [StatLite Metrics v1](https://github.com/PVRLabs/statlite/blob/v0.11.3/docs/statlite-metrics-v1.md).
The patch adds no dependencies. This is an experiment with Blood 0.0.28,
outside StatLite’s supported integrations.

> **Linux only. CPU requires `getconf CLK_TCK` to return 100.** Other rates
> produce incorrect CPU values. The counters update independently, so a
> concurrent scrape can see a partially recorded reply. We checked totals
> after traffic stopped.

![StatLite showing the restart, requests, errors, latency, RSS and CPU](dashboard.png)

## What we observed

After 21 warm-up requests we restarted Todo with the same SQLite database.
StatLite detected the change in `started_at`, assigned a second application
run and reported zero failed polls. The gap in the charts separates the runs.

The [workload](traffic.sh) then submitted 60 forms and fetched 120 pages.
It also requested 20 missing paths and submitted 12 forms that failed the
CSRF check. The [snapshot at workload completion](final-snapshot.json)
matched all **212 requests**. Its 32 client errors include the 20 exact 404s.
No 5xx response was induced. A second scrape left all HTTP totals unchanged.

* Mean handler time was **4.11 ms** (0.871383481 seconds across 212 replies).
  The patch times buffered replies, excluding network transfer and open SSE
  streams. We did not measure browser activity or database health.
* Process RSS reached **13.10 MiB** at workload completion. The executable
  and live SQLite files together occupied 8.59 MiB, excluding Web assets,
  system libraries and StatLite.

### Process validation

Blood 0.0.28's native RSS and host telemetry calls required additional
capabilities in this package. The patch instead uses existing file access
on the scrape path, without spawning helpers or adding dependencies.

* `runtime_heap_used_bytes` is process RSS from VmRSS in /proc/self/status,
  converted from KiB to bytes. It includes memory outside the managed heap.
* `process_cpu_usage` is the change in user plus system ticks (fields 14 and
  15 of /proc/self/stat) divided by 100 and elapsed seconds. The first sample,
  overlapping updates and intervals below 100 ms omit CPU. Short windows have
  10 ms quantization. Manual scrapes also advance the CPU baseline.
* Before starting StatLite, warm the page once, scrape, request
  `/active?nojs=1` 120 times with 12 ms pauses, then scrape again. Immediately
  after each scrape read the same fields from /proc/PID/status and /proc/PID/stat
  externally and time the interval with Python's time.monotonic(). The final
  RSS matched exactly at 12,025,856 bytes. Linux counted 87 user and 5 system
  ticks, or 0.35084 cores versus 0.35083 reported. Another idle scrape reported
  zero CPU and left all HTTP totals unchanged.

### Four paired launches

| Median or file size | Original | Instrumented |
| --- | ---: | ---: |
| Startup | 16.18 ms | 16.89 ms |
| Idle RSS | 9,596 KiB | 9,632 KiB |
| Executable | 7,559,584 bytes | 7,612,832 bytes |

The binary grew by **52 KiB**. The [individual readings](launches.csv)
include a 174.66 ms instrumented startup. Four pairs give too little evidence
to estimate overhead reliably. We alternated launch order, used fresh seeded
databases and left StatLite off. Startup includes a successful health GET.
We sampled idle RSS two seconds later.

## Reproduce in Linux

Use a disposable directory on disk in an x86-64 Linux VM. Copy [metrics.patch](metrics.patch), [measure.py](measure.py),
[traffic.sh](traffic.sh) and [statlite.yaml](statlite.yaml) there. Both final builds ran on Ubuntu 24.04.4, four vCPUs, 8 GiB RAM,
Clang 18.1.3 and no swap. Use Git, curl, Python 3 and the C development headers.
Run `getconf CLK_TCK` first. Proceed only if it prints `100`.

```sh
u=https://github.com/PVRLabs/statlite/releases/download/v0.11.3
f=statlite_0.11.3_linux_amd64.tar.gz
curl -fsSLO "$u/$f"
curl -fsSL "$u/$f.sha256" | sha256sum -c - && tar xf "$f"
./statlite --version

url=https://github.com/anomalyco/blood/releases/download/v0.0.28
f=blood-0.0.28-linux-x86_64.tar.gz
curl -fsSLO "$url/$f"
curl -fsSL "$url/SHA256SUMS.txt" | grep "$f" | sha256sum -c - && tar xf "$f"
./blood --version
git clone https://github.com/anomalyco/blood-web.git web
git -C web checkout --detach e93683628cf707a47264ca13e3ffe94f2727557e
(cd web && ../blood build todo.server.main -o ../base)
(cd web && ../base --db ../first.db)
```

Fetch `http://127.0.0.1:8545/?nojs=1`, then stop the baseline with Ctrl-C.
Blood Web pins Blood 0.0.28 (compiler #de7e0ab5, store #b6a0044a).
Builds use the release compiler and Web lockfile.

```sh
cp -R web trial
git -C trial apply ../metrics.patch
(cd trial && ../blood build todo.server.main -o ../instrumented)
(cd web && python3 ../measure.py "$PWD/../base" "$PWD/../instrumented")
(cd web && ../instrumented --db ../todo.db)
```

From a second VM terminal in the experiment directory, run
`./statlite --config "$PWD/statlite.yaml"`. Both services bind to loopback.
Keep port 8545 private. The endpoint has no authentication. Use a loopback
SSH tunnel to port 19090 for the dashboard. Five-second polls give multiple
samples during the one-minute workload. The normal default is 30 seconds.

After the first poll, run `sh traffic.sh 6` in another terminal. Wait for
another poll, stop the Todo process and relaunch it with the same database
while StatLite stays running. After a poll, run `sh traffic.sh 60`. Compare
the printed snapshot with another `curl -fsS http://127.0.0.1:8545/statlite/metrics`.
Use fresh database paths to repeat the experiment.

The patch contains upstream Blood Web source under the
[MIT license](LICENSE-blood-web), copyright 2026 Anomaly.
