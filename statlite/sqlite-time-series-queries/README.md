# SQLite time-series query optimization

This package contains selected evidence for the [article on optimizing SQLite time-series queries](https://pvrlabs.xyz/articles/sqlite-time-series-query-optimization.html). It includes the primary Linux storage measurements and separate endpoint query-plan diagnostics. It is a curated selection of results relevant to the article, not the complete certification record. The fixture, benchmark harness, and full operational measurements are not included, so this package does not independently reproduce the benchmark.

## Workload and comparison

A generated six-month database contained 2,592,030 polls and approximately 31.62 million samples for five targets. The collection interval was 30 seconds. The fixture included restarts, failed polls and partial samples. The primary query selected a fixed 90-day window using six-hour buckets. Both results contained 361 chart points.

The baseline was the already optimized scan reader at [a013f90](https://github.com/PVRLabs/statlite/commit/a013f900f75031298bf1e1df30dd48a9ea33911b). The candidate combined ordered endpoint queries with a new index. These measurements do not isolate the index from the query change. Both were built with Go 1.27.4 for Linux x86-64 and tested in a local Lima VM with one vCPU, 512 MiB configured RAM (about 456 MiB usable) and no swap.

Storage timings cover reading and aggregation, excluding HTTP and JSON encoding. Warm results use one warmup followed by 11 timed calls. Cold results use five fresh processes per variant after syncing and dropping guest filesystem caches. Host caches could remain warm. CPU is process user plus system time per query, averaged over the measured calls. The JSON series hashes include native latest, current disk, and first native poll ID. Matching hashes verify the recorded outputs, but the JSON itself is not included.

| 90-day storage query | Scan | Endpoint queries and index |
| --- | ---: | ---: |
| Warm median | 503.5 ms | 58.1 ms |
| Warm maximum | 575.4 ms | 64.5 ms |
| Warm CPU per query | 494.3 ms | 58.0 ms |
| Cold median | 847.4 ms | 250.4 ms |
| Cold CPU per query | 752.8 ms | 193.6 ms |

The individual samples, average CPU and output hashes are in [storage-results.json](storage-results.json). Run `python3 check-results.py` to recompute the displayed medians, maximums and rounded CPU figures and check recorded checksum parity. This checks the curated data, not the original workload or the correctness of the omitted chart JSON.

## Endpoint plans

[Endpoint query plans](endpoint-query-plans.txt) and [forced-index comparisons](endpoint-index-comparison.txt) come from a separate read-only diagnostic on the same fixture before its dates were shifted for the Linux timing run. They use SQLite 3.54.1 through modernc.org/sqlite v1.62.0. The SQL, bindings and results are preserved. The forced-index diagnostic changes only the index selected for each query shape. The 259,200 figure counts target/time candidates. Actual rows visited and physical page reads were not measured. The index comparison is not a timed ablation.

The production time formatter binds UTC timestamps without a suffix. Legacy stored timestamps can end in `Z`. At an exact request end, a legacy timestamp with that suffix sorts after the unsuffixed bound and can be excluded by both selector paths. The diagnostic window ended between polls.
