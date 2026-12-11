#!/usr/bin/env python3
"""Time sequential PostgreSQL operations over IPv4 loopback."""

from statistics import median
from time import perf_counter_ns
import psycopg2

def connect(mode):
    return psycopg2.connect(host='127.0.0.1', sslmode=mode,
                            gssencmode='disable', connect_timeout=3)


def measure(mode):
    with connect(mode) as connection, connection.cursor() as cursor:
        info = connection.info
        if info.ssl_in_use != (mode == 'require'):
            raise RuntimeError(f'Unexpected TLS state for sslmode={mode}')
        print(f'{mode}: ssl_in_use={info.ssl_in_use}, '
              f'protocol={info.ssl_attribute("protocol")}, '
              f'cipher={info.ssl_attribute("cipher")}')
        for _ in range(100):
            cursor.execute('SELECT 1')
        start = perf_counter_ns()
        for _ in range(2000):
            cursor.execute('SELECT 1')
        query_us = (perf_counter_ns() - start) / 2000 / 1000
    connection.close()
    start = perf_counter_ns()
    for _ in range(40):
        connect(mode).close()
    connect_ms = (perf_counter_ns() - start) / 40 / 1e6
    return query_us, connect_ms

print('PostgreSQL client library:', psycopg2.extensions.libpq_version())
samples = {'disable': [], 'require': []}
for i in range(5):
    for mode in (('disable', 'require') if i % 2 == 0 else ('require', 'disable')):
        samples[mode].append(measure(mode))
for mode, results in samples.items():
    print(mode, 'rounds (us/query, ms/connect):', [tuple(round(v, 3) for v in r) for r in results])
    print(mode, 'medians (us/query, ms/connect):', [round(median(values), 3) for values in zip(*results)])
