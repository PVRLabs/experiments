# Alpine, Debian and Ubuntu on a 512 MiB VM

On December 27, 2026, all three installations served 100 requests/s.
Median available memory during traffic was 254.0 MiB on Alpine, 206.6 MiB
on Debian and 122.3 MiB on Ubuntu. Most of the gap was present at boot.

See the [findings](findings.md), [disk accounting](disk-baselines.md)
and [nine runs in execution order](runs.csv). Run `python3 analyze.py` here
with Python 3.8+ to check run counts and memory bounds and print medians and
ranges from the rounded CSV. Use the minimum of low_mib for worst headroom.

## Method

We ran one Lima/QEMU guest at a time on the same x86-64 host with one vCPU,
512 MiB, disk-backed /tmp and no swap or zram. We rotated the starting
guest each round. Images were Alpine 3.25.1 cloudinit r0, Debian 13.8
(genericcloud build 20261217-2695) and Ubuntu 26.10 (server build 20261203).
We rebooted between runs and started with fresh application and monitoring data.

Market Replay Portfolio used CoilBase Core and Jex 0.4.0, Temurin 27+35
(G1, 16 MiB initial and 80 MiB maximum heap), a four-connection Hikari pool,
PostgreSQL 19.0 and StatLite 0.11.2. PostgreSQL allowed five connections
including one reserved for a superuser. Shared buffers and maintenance work
memory were 16 MiB each, work memory 1 MiB, JIT and parallel query workers off.

After measuring the OS baseline we started PostgreSQL, the app and monitoring
in sequence. After both monitoring targets responded we recorded disk usage,
waited 30 seconds at idle and drove mixed portfolio traffic over eight
persistent connections (seed 42, hourly fixture steps). We held 100 requests/s
through 30 seconds of warm-up and 60 seconds of measurement. Each run completed
3,000 warm-up and 6,000 measured requests with no errors, timeouts, unsent
requests or OOM kills. Disk growth includes 30 seconds of recovery and a
further 120 seconds without driver traffic.

## Reading the data

Boot, idle and load are within-run median Linux MemAvailable samples.
Low is the smallest measured sample and total is MemTotal. During traffic
we sampled about once a second. Stack PSS is the median of simultaneous
process sums. Component peaks are independent. CPU, I/O wait, steal and
driver latency percentiles cover measured traffic unless marked warm.
Startup intervals use guest monotonic time. See the findings for boundaries.

This is a summary dataset. The CSV supports comparisons across runs.
It omits raw time series, request logs, service inventories, deployment
artifacts and the workload harness. Boot page counters, idle CPU, dispatch
lag and request checks are reported observations. They cannot be recomputed
from the CSV. The method describes the setup for comparable tests.
