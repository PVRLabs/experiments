# PostgreSQL on a small Linux server

A practical starting configuration for a dedicated PostgreSQL instance on a 256 MiB server is [postgresql-256m.conf](config/postgresql-256m.conf). PostgreSQL 19.0 completed a short mixed read/write workload on Debian 13.8 with four concurrent clients, no observed swap or OOM kills, and one completed autovacuum per run. The database and load driver shared the VM. This result does not establish room for a colocated application or long-term production stability.

Keep overrides minimal. Add settings when evidence or an operational requirement justifies them. The configuration is a starting point for small workloads, not a universal recommendation.

## Apply on Debian

Install the standard upstream PGDG PostgreSQL 19 package using the [official Debian repository instructions](https://www.postgresql.org/download/linux/debian/). On Debian, a packaged cluster is typically named `19/main`. Verify the cluster with `pg_lsclusters` and adapt the commands below for a different name or version. Review existing overrides first, particularly `/etc/postgresql/19/main/conf.d/` and `postgresql.auto.conf`.

```sh
sudo install -m 644 config/postgresql-256m.conf /etc/postgresql/19/main/conf.d/90-low-memory.conf
sudo systemctl restart postgresql@19-main
sudo -u postgres psql -X -c "SELECT name, setting, unit, source, pending_restart FROM pg_settings WHERE name IN ('max_connections','superuser_reserved_connections','jit','max_parallel_workers_per_gather','max_parallel_workers','shared_buffers','work_mem','maintenance_work_mem','io_method','autovacuum','fsync','wal_level') ORDER BY name"
```

- `max_connections = 5` limits backend slots. One is reserved for a superuser, leaving at most four ordinary connections when no other reservations apply. Set the combined maximum across all application pools to at most four, accounting for migrations, monitoring and other ordinary clients. Use fewer connections when appropriate.
- `shared_buffers = '16MB'` leaves more memory available to the operating system cache. It does not cap the total database footprint.
- `work_mem = '1MB'` limits memory per eligible operation, not per connection. Sorts and hashes may spill to disk.
- `maintenance_work_mem = '16MB'` reduces the memory budget for maintenance. With the default `autovacuum_work_mem = -1`, autovacuum inherits this value.
- `jit = off` and the two parallel-worker settings disable JIT and parallel query workers for this small-server baseline. Workloads that benefit from these features need separate evaluation.

Durability, autovacuum, checkpoints, WAL buffers and I/O method retain their defaults. Verify effective settings after upgrades. Size the whole server for the operating system, filesystem cache, database, connections and any colocated application.

## Evidence and tradeoffs

The original read-only comparison used PostgreSQL 18.6 on Ubuntu at 512 MiB, followed by a short 256 MiB test. See its [method, results and evidence](../light-memory-p95/README.md). The newer write follow-up used PostgreSQL 19.0 on Debian 13.8. Those environment changes prevent attributing differences across experiments to tuning.

The write follow-up compared the recommended baseline A with B, which added `autovacuum_max_workers = 1`, `autovacuum_work_mem = '8MB'` and `hash_mem_multiplier = 1.0`. B did not demonstrate a clear benefit, so the reference retains A. Results from two repetitions per configuration follow. Peak PSS is sampled PostgreSQL process memory and does not include the whole guest.

The reproduction copy [scripts/a.conf](scripts/a.conf) is the frozen configuration used for the PostgreSQL 19 benchmark. The [recommended configuration](config/postgresql-256m.conf) may evolve independently as evidence changes.

| Run | Configuration | Peak PSS MiB | Minimum available MiB | Operations/s | Point p95 ms | Update p95 ms | Delete transaction p95 ms | Aggregate p95 ms |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | B | 51.3 | 71.8 | 676 | 6.01 | 15.06 | 17.64 | 107.05 |
| 2 | A | 50.5 | 72.1 | 690 | 5.85 | 15.82 | 17.16 | 102.17 |
| 3 | A | 55.3 | 74.7 | 711 | 5.88 | 15.42 | 17.18 | 104.43 |
| 4 | B | 52.2 | 69.7 | 733 | 5.84 | 14.84 | 16.47 | 104.23 |

A local Lima VM on an x86-64 Mac had one vCPU, 256 MiB allocated RAM, 211 MiB usable and no swap. Each run restored the same 700,000-row, 222 MB fixture, warmed for 20 seconds and measured for 80 seconds. Four clients used 60% point reads, 15% range reads, 5% sorted aggregates, 15% updates and 5% delete/reinsert transactions. The order was B-A-A-B. The driver occupied roughly 25 MiB RSS, and the full suite took 419 seconds. Results and counters are in [the summary CSV](results/mixed-write-summary.csv).

Each run recorded one completed fixture autovacuum, but the measurement does not establish concurrent autovacuum behavior or its precise overlap with measurement. No completed checkpoint was recorded. Representative plans did not show hash operations. The comparison cannot attribute effects to individual settings or establish that the B settings are ineffective in other workloads. Two repetitions and a warm cache limit conclusions.

The deliberately spilling aggregate generated approximately 8.5–9.2 GiB of PostgreSQL temporary-file bytes per run. Physical disk writes were approximately 8.7–9.3 GiB per run. Temp byte counts are cumulative I/O, not simultaneous disk space. PostgreSQL buffer reads can be satisfied by the OS cache. The final statistics snapshot includes work draining after the measured window, and PostgreSQL statistics can lag. The query mix and short duration are not a general stability test.

## Reproduce the follow-up

Use a fresh, disposable Debian 13 guest with 256 MiB RAM, one vCPU, no swap, disk-backed `/tmp` and `/var/tmp`, and enough disk space. These scripts change system configuration, create a local test role and database, restart PostgreSQL and drop the experiment database. Never run them on a production system. The fixture password is intended only for the isolated guest.

From this directory, as root, run `scripts/setup.sh` to install the PGDG package and Python driver, and `scripts/disable-maintenance.sh` to disable unrelated scheduled guest maintenance. Reboot, check package activity, timers, memory and swap, and verify disk backing. Ensure `19/main` is the only cluster owned by the postgres account. Apply `scripts/a.conf` to `/etc/postgresql/19/main/conf.d/experiment.conf`, restart the cluster, then run `scripts/prepare-fixture.sh` once. The scripts assume default Debian local peer and TCP password authentication.

Smoke-check both variants with `sudo scripts/run-suite.sh /var/tmp/pg-smoke 2 4`. For the measured suite use `sudo scripts/run-suite.sh /var/tmp/pg-run` with a new output path. It randomly chooses ABBA or BAAB and limits execution to eight minutes. Per-run `end.time` marks successful analysis. Partial results remain available on failure. Raw generated samples stay local; the curated CSV above is the published result.

## Revision history

- 2026-12-20: Baseline A retained after the Debian/PostgreSQL 19 mixed-write follow-up. B showed no clear benefit. The earlier PostgreSQL 18 read-only results remain available separately.
