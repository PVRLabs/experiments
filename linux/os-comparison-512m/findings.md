# Analysis and learnings

All three 512 MiB VM deployments handled the tested 100 RPS workload. Across
nine runs, each completed all 6,000 measured requests without errors, timeouts,
unsent requests or OOM kills. Alpine retained about **2.1× Ubuntu's available
memory under load**, with Debian between them. This is a comparison of the
three prepared cloud-image installations on one x86-64 host. The measured
workload lasted 60 seconds after 30 seconds of warm-up.

## Memory headroom

Values are medians across the three runs per guest, except the worst measured
minimum, which is the lowest sample across all three runs. Boot, idle and
measurement medians are first calculated within each run. All figures are MiB.

| Guest | Actual MemTotal | Boot available | Stack idle available | Measured available | Worst measured minimum |
| --- | ---: | ---: | ---: | ---: | ---: |
| Alpine | 461.6 | 390.3 | 271.1 | 254.0 | 247.4 |
| Debian | 459.2 | 359.0 | 226.8 | 206.6 | 200.3 |
| Ubuntu | 446.0 | 267.6 | 147.6 | 122.3 | 99.6 |

- Alpine's typical advantage over Ubuntu was 132 MiB under load. About 123 MiB
  of gap was already visible at boot, with the benchmark services stopped.
  The actual guest memory totals account for about 16 MiB of that boot gap.
  The remaining roughly 107 MiB reflects the difference in
  `MemTotal − MemAvailable` at that checkpoint, an estimate rather than
  a process memory total.
- Boot medians show 13.6 / 37.9 / 76.4 MiB of anonymous pages and
  16.6 / 27.3 / 41.5 MiB of unreclaimable slab on Alpine / Debian / Ubuntu.
  These counters support a difference in resident userspace and kernel
  footprint. File cache is partly reclaimable and enters the kernel's
  `MemAvailable` estimate. It cannot be charged byte-for-byte against headroom.
  The captures do not assign the difference to individual services or kernel settings.
- The median of each run's simultaneous stack PSS was 181.8 MiB on Alpine,
  197.5 MiB on Debian and 179.0 MiB on Ubuntu. Ubuntu's stack total was close to
  Alpine's even though its guest had much less available memory. Java was the
  largest measured component. Debian's median Java PSS was about 20 MiB above
  Alpine's, partly offset by PostgreSQL. The musl and glibc JDK builds, distro
  kernels and packaged dependencies are all part of this comparison.
- Ubuntu's round-two retry had the lowest measured headroom, 99.6 MiB, and
  the highest Java peak PSS, 153.1 MiB versus 131.3 and 132.8 MiB in its other
  runs. Its measured CPU and latency were within Ubuntu's observed ranges.
  Keep this run in the comparison. The captures establish the co-occurrence,
  with insufficient evidence to attribute the increase to a JVM subsystem.

## CPU, components and responsiveness

CPU busy is the percentage of the guest's single vCPU from first-to-last
sample deltas in each phase. It excludes idle, I/O wait and steal. PSS
columns are the median of the three per-run measurement-window peaks. The
PostgreSQL value is the peak of the process PSS sum computed at each sample.
Component peaks can occur at different times.

| Guest | Boot CPU busy % | Stack idle CPU busy % | Warm-up CPU busy % | Measured CPU busy % | Measured I/O wait % | Java peak PSS MiB | PostgreSQL peak PSS MiB | StatLite peak PSS MiB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Alpine | 1.45 | 3.35 | 42.16 | 25.80 | 2.49 | 130.93 | 42.75 | 13.89 |
| Debian | 1.62 | 3.85 | 46.30 | 31.75 | 2.89 | 145.28 | 39.30 | 13.53 |
| Ubuntu | 1.14 | 3.15 | 43.08 | 26.52 | 2.59 | 132.83 | 39.25 | 11.12 |

Alpine and Ubuntu's measured CPU ranges overlap. Debian used roughly five to
six more percentage points of CPU under load, with more I/O wait and higher
request latency in these runs. Driver p95 ranges were 5.75–5.89 ms on Alpine,
6.28–6.35 ms on Debian and 5.95–6.05 ms on Ubuntu. Driver p99 ranged from
7.25 to 11.03 ms across all runs, and p99 dispatch lag stayed at or below
0.61 ms. Guest steal was at most 0.05% during measurement. These results
describe short-run responsiveness at the tested rate.

## Startup and operations

| Guest | PostgreSQL ready, s | App ready with initial quotes, s | StatLite launch to idle marker, s | Full stack startup, s |
| --- | ---: | ---: | ---: | ---: |
| Alpine | 0.48 | 5.96 | 0.61 | 7.43 (7.26–8.57) |
| Debian | 2.71 | 6.17 | 0.70 | 9.92 (9.90–9.95) |
| Ubuntu | 2.70 | 7.77 | 1.13 | 12.05 (11.90–12.19) |

Startup values are medians of guest monotonic marker differences. Full stack
startup starts at the end of the post-reboot OS baseline and ends after both
first StatLite polls and the seeded disk capture. The individual intervals
include service wrappers, readiness checks and orchestration and are
observations of this harness. Alpine's OpenRC service and the APT guests'
`pg_ctlcluster` wrappers make the PostgreSQL intervals deployment-level
measurements. These timings exclude VM boot.

- **Alpine** used OpenRC, the musl Temurin build and PostgreSQL from Alpine main.
  Its image already had disk-backed `/tmp`. Preparation added `findmnt` to
  verify the storage policy after reboot. Its recorded service list included
  networking, chronyd, SSH and acpid.
- **Debian** used systemd, glibc Temurin and PGDG PostgreSQL. Its preflight
  showed the core systemd networking, journal, device and user services.
  The APT guests used a persistent disk-backed bind mount for `/tmp`.
- **Ubuntu** also used systemd, glibc Temurin and PGDG PostgreSQL. Its recorded
  unit list included additional services such as ModemManager, multipathd,
  polkit, rsyslog, udisks2 and Snap. The initial NIC rename delayed first boot,
  a later kernel upgrade left two kernels installed, and Snap's
  socket-activation transition aborted one pre-traffic attempt. The retry
  used the same measured configuration. The APT guests' update timers and
  periodic updates were disabled, and Ubuntu's Snap refresh was held.

See [disk baselines](disk-baselines.md) for reconstructed OS footprints and
adjusted seeded readings. The first checkpoints took approximately 578 MiB on
Alpine, 1,401 MiB on Debian and 3,147 MiB on Ubuntu after exclusions. Adjusted
growth through the extension was about 11 MiB per run on each guest.
