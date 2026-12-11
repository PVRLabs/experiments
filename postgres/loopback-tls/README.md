# PostgreSQL TLS overhead on TCP loopback

How much latency does TLS add when the PostgreSQL client and server share a
machine? This probe isolates two operations that matter differently to a
connection pool. With TLS enabled on the server, TLS added **16.303 µs**
per trivial query on a reused connection and **2.546 ms** per fresh
connection and close, including authentication.

## Environment

The December 2026 measurement ran on a Debian 13 QEMU/KVM guest with one
vCPU, 512 MiB allocated RAM, and no swap. The Linux host used an AMD Ryzen 7
4700U. The Python psycopg2 client and PostgreSQL 18.7 (Debian package
`18.7-1.pgdg13+5`) both ran in the guest and communicated over
`127.0.0.1`. The server had `ssl=on`, a minimum protocol of TLS 1.2, and
SCRAM-SHA-256 password authentication with 4,096 iterations. The exact
Python, psycopg2, and libpq versions were not captured.

## Method

Five paired rounds compared `sslmode=disable` and `sslmode=require` on the
same server. Plaintext ran first in rounds 1, 3, and 5. TLS ran first in
rounds 2 and 4. For each mode in each round, the client performed these steps:

1. Opened a connection and checked its actual TLS state through
   psycopg2's libpq-backed `connection.info.ssl_in_use`. The original
   script required `False` for `disable` and `True` for `require` on each
   reused connection. All five pairs completed those assertions. The
   original timing capture did not retain the negotiated protocol version
   or cipher, or log TLS state individually for the fresh connections.
2. Issued 100 untimed `SELECT 1` statements on that connection, then
   timed 2,000 sequential `cursor.execute('SELECT 1')` calls in the
   same transaction. Dividing the elapsed time by 2,000 gave one mean.
3. Timed 40 sequential connection opens and closes using the same mode,
   with password authentication and no application SQL. Dividing the
   elapsed time by 40 gave a second mean.

The clock was Python's monotonic `perf_counter_ns`. The server configuration
stayed the same throughout both modes. The client used `require` to force
TLS negotiation. This experiment did not measure certificate identity
verification.

## Results

| Operation | Plaintext | TLS | Absolute increase | Increase vs. plaintext |
|---|---:|---:|---:|---:|
| Reused connection, `SELECT 1` | 33.256 µs | 49.559 µs | +16.303 µs | +49.02% |
| Fresh connection and close, including authentication | 8.625 ms | 11.171 ms | +2.546 ms | +29.52% |

Each latency in the table is the **median of five per-round means**. The
probe recorded elapsed time for batches, so it cannot report individual
query or connection latency percentiles. The [original timing output](results/timing.txt)
contains all five means per mode and operation at the precision emitted
by the measurement script. Differences use the published medians, with
plaintext as the percentage denominator.

The fresh connection result includes the PostgreSQL handshake, TLS
negotiation when enabled, password authentication, and closing the
connection. A pooled app pays that cost when opening a physical
connection. The query result describes this sequential loopback probe.
CPU, memory, and full application performance were outside its scope.

## Reproduce

Use a disposable PostgreSQL server with TLS enabled and a server certificate
configured, listening on IPv4 loopback. Use a test database and login with
password authentication. For results comparable to the original, use
PostgreSQL 18.7, SCRAM-SHA-256 with 4,096 iterations, and run both the client
and server in the same idle guest. Ensure a loopback `host` rule permits
both modes, with `scram-sha-256` as the authentication method. Confirm
`SHOW ssl;` returns `on`.

Install Python 3 and psycopg2, such as Debian's `python3-psycopg2` package.
Supply the login details through libpq environment variables and a local
password file with mode `0600`. Run from this directory:

```sh
PGDATABASE=tls_probe PGUSER=tls_probe PGPORT=5432 \
  PGPASSFILE="$HOME/.pgpass" python3 scripts/measure.py
```

The [measurement script](scripts/measure.py) retains the original round
order, query counts, connection counts, and timing boundaries. It takes
connection details from libpq rather than embedding credentials, explicitly
disables GSS encryption to keep the two modes unambiguous, and prints
the negotiated TLS state, protocol, and cipher for each reused
connection before timing starts.
