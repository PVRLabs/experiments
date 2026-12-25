# CoilBase authentication memory usage

Adding authentication dependencies to the classpath left memory usage within
the baseline's observed range. The full [CoilBase](https://github.com/PVRLabs/coilbase)
Task Tracker used **22.0 MiB more RSS under load (+18.6%)** than the baseline
with those dependencies present. The full application also adds generated
controllers and routes, so this difference includes more than pac4j.

## Task Tracker

| Metric | A · No auth JARs | B · Auth disabled | C · Auth enabled |
| --- | ---: | ---: | ---: |
| Idle RSS | 111.8 MiB | 113.1 MiB | 133.7 MiB |
| Loaded RSS | 119.6 MiB | 118.2 MiB | 140.1 MiB |
| Loaded RSS range across runs | 115.5–121.7 MiB | 115.0–120.2 MiB | 140.0–140.7 MiB |
| Startup to first HTTP 200 | 895 ms | 965 ms | 1,178 ms |
| Loaded CPU, one logical core | 9.0% | 9.5% | 9.7% |
| Account read p95 | 2.59 ms | 2.54 ms | 2.51 ms |
| Task update p95 | 2.55 ms | 2.24 ms | 2.45 ms |

A and B ran identical loopback routes with a fixed account ID. B added
10 authentication dependencies to A's 15 JARs. C used B's classpath and
enabled browser sessions and Bearer authentication. All three used the same
repositories, in-memory H2 schema, two seeded tasks and Hikari pool settings.
C generated three bcrypt hashes at startup. A and B used placeholders.

### Method

- CoilBase 0.4.1-SNAPSHOT development build, macOS 15.8.3 x86-64,
  Temurin 21.0.10, G1, `-Xms32m -Xmx128m`.
- Start fresh JVMs in orders ABC, BCA and CAB. Poll `GET /` until HTTP 200.
  Sample idle RSS after three seconds. Sign in once for C before warm-up.
- Use one persistent connection at 30 requests/s. Repeat four `GET /account`
  requests and one `POST /tasks/1/complete`. Warm up for 90 requests, then
  measure 180. The first warm-up POST completes the task. Timed updates
  repeat the same owner-scoped SQL on that row.
- Sample process RSS with `ps` each second. Take the median of six samples
  per run, then the median across runs. Compute differences before rounding.
  CPU is process CPU time divided by elapsed time. Latencies include reading
  the response. Report the median of the three per-run p95s.

### Separate diagnostics

One additional JVM per variant reported 32 MiB committed heap at idle and
after load. Class loading logs showed zero classes from the adapter, pac4j,
Caffeine or Spring Security Crypto in A and B, and 163 in C.

Four connections sharing one session completed 720 requests in six seconds.
JFR recorded no `BrowserSessions` monitor waits of 1 ms or longer. This
short loopback test leaves heavier loads and shorter waits unmeasured.

After that test, 20 successful login POSTs took a median 66.8 ms. Each used
a fresh CSRF token. In a separate JVM, bcrypt verification at cost 10 took
a median 60.6 ms over 25 checks after 10 warm-ups.

## Earlier standalone demo

| Process | Three post-traffic RSS samples (KiB) | Median |
| --- | --- | ---: |
| Plain Jex | 86,852 / 86,236 / 87,516 | 84.8 MiB |
| Adapter demo | 93,572 / 96,972 / 98,232 | 94.7 MiB |

The earlier demo used **9.9 MiB more RSS (+11.7%)** than plain Jex serving
fixed responses. It used the same OS, JDK and heap settings, demo credentials
and no database or TLS. Each run exercised 50 sequential login, account,
Bearer and logout cycles. The demo also checked rejection after logout.
RSS was sampled three seconds after traffic stopped. These post-traffic
readings are separate from the Task Tracker's under-load measurements.

## Recalculate the results

Run the following from this directory with Python 3.8+ and its standard library.

```sh
python3 summarize.py
```

The [measurements](measurements/) directory contains the nine main runs, three diagnostic
runs, bcrypt timings and standalone readings. The script reanalyzes the
saved measurements. The exact development build and original launchers
are outside this evidence package.
