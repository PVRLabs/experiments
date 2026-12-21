#!/usr/bin/python3
"""Four persistent clients, idle and measured sampling; run as root in the guest."""
import argparse
from array import array
import csv
import json
import random
import subprocess
import threading
import time
from pathlib import Path
import psycopg2

parser = argparse.ArgumentParser()
parser.add_argument('output', type=Path)
parser.add_argument('--idle', type=float, default=5)
parser.add_argument('--warmup', type=float, default=20)
parser.add_argument('--duration', type=float, default=50)
args = parser.parse_args()
args.output.mkdir(parents=True, exist_ok=False)
connection = dict(host='127.0.0.1', dbname='experiment', user='experiment', password='experiment', connect_timeout=10)
conns = [psycopg2.connect(**connection) for _ in range(4)]
for conn in conns:
    conn.autocommit = True
stop = threading.Event()
phase = 'idle'
rows = {kind: array('d') for kind in ('point', 'range', 'aggregate', 'update', 'delete')}
errors = []
queries = {
    'point': 'SELECT payload FROM items WHERE id = %s',
    'range': 'SELECT count(*) FROM items WHERE id BETWEEN %s AND %s',
    'update': 'UPDATE items SET bucket = (bucket + 1) %% 10000 WHERE id = %s',
    'delete': 'DELETE FROM items WHERE id = %s RETURNING id, bucket, payload',
    'aggregate': 'SELECT sum(bucket) FROM (SELECT bucket FROM items WHERE id <= 12000 ORDER BY payload OFFSET 4000 LIMIT 1) s',
}

def sample():
    with (args.output / 'memory.csv').open('w', newline='') as f:
        writer = csv.writer(f)
        writer.writerow(['timestamp', 'phase', 'pss_kib', 'rss_kib', 'mem_available_kib', 'swap_free_kib', 'pswpin', 'pswpout', 'driver_rss_kib'])
        while not stop.is_set():
            sample_phase = phase
            pss = rss = 0
            for proc in Path('/proc').iterdir():
                if not proc.name.isdigit():
                    continue
                try:
                    if int(proc.joinpath('status').read_text().split('Uid:')[1].split()[0]) != postgres_uid:
                        continue
                    values = proc.joinpath('smaps_rollup').read_text().splitlines()
                    for line in values:
                        if line.startswith('Pss:'): pss += int(line.split()[1])
                        if line.startswith('Rss:'): rss += int(line.split()[1])
                except (FileNotFoundError, ProcessLookupError, IndexError):
                    continue
            mem = dict((line.split(':')[0], int(line.split()[1])) for line in Path('/proc/meminfo').read_text().splitlines() if line.startswith(('MemAvailable:', 'SwapFree:')))
            vm = dict(line.split() for line in Path('/proc/vmstat').read_text().splitlines() if line.startswith(('pswpin ', 'pswpout ')))
            driver_rss = next(int(line.split()[1]) for line in Path('/proc/self/status').read_text().splitlines() if line.startswith('VmRSS:'))
            if not pss or not rss:
                raise RuntimeError('missing PostgreSQL memory')
            timestamp = time.time()
            if phase != sample_phase:
                continue
            writer.writerow([timestamp, sample_phase, pss, rss, mem['MemAvailable'], mem['SwapFree'], vm['pswpin'], vm['pswpout'], driver_rss])
            f.flush()
            stop.wait(1)

def sampler():
    try:
        sample()
    except Exception as exc:
        errors.append(f'sampler failed: {exc!r}')
        stop.set()

def worker(conn, index):
    rng = random.Random(1234 + index)
    try:
        with conn.cursor() as cur:
            while not stop.is_set():
                current = phase
                if current == 'drain':
                    cur.execute('SELECT pg_stat_force_next_flush()')
                    drained[index].set()
                    resume.wait()
                    continue
                if current not in ('warmup', 'measured'):
                    stop.wait(0.005)
                    continue
                choice = rng.choices(['point', 'range', 'aggregate', 'update', 'delete'], [60, 15, 5, 15, 5])[0]
                item = rng.randint(index * 175000 + 1, (index + 1) * 175000 - 99)
                params = (item, item + 99) if choice == 'range' else None if choice == 'aggregate' else (item,)
                start = time.monotonic()
                if choice == 'delete': conn.autocommit = False
                cur.execute(queries[choice], params)
                if choice == 'delete':
                    deleted = cur.fetchone()
                    if deleted is None: raise RuntimeError('delete missed row')
                    cur.execute('INSERT INTO items (id, bucket, payload) VALUES (%s, %s, %s)', deleted)
                    conn.commit()
                    conn.autocommit = True
                elif cur.description: cur.fetchall()
                elif cur.rowcount != 1: raise RuntimeError(f'{choice} affected {cur.rowcount} rows')
                elapsed = time.monotonic() - start
                if current == 'measured' and phase == 'measured':
                    rows[choice].append(elapsed)
    except Exception as exc:
        errors.append(repr(exc)); stop.set()

import pwd
postgres_uid = pwd.getpwnam('postgres').pw_uid
with (args.output / 'processes.txt').open('w') as f:
    subprocess.run(['ps', '-u', 'postgres', '-o', 'pid,ppid,rss,args'], stdout=f, check=True)
# Inspect representative plans without executing any writes.
with conns[0].cursor() as cur:
    plans = {}
    for kind, sql in queries.items():
        params = (1, 100) if kind == 'range' else None if kind == 'aggregate' else (1,)
        cur.execute('EXPLAIN (FORMAT JSON) ' + sql, params)
        plans[kind] = cur.fetchone()[0]
    (args.output / 'plans.json').write_text(json.dumps(plans, indent=2))

drained = [threading.Event() for _ in conns]
resume = threading.Event()
threads = [threading.Thread(target=sampler)] + [threading.Thread(target=worker, args=(c, i)) for i, c in enumerate(conns)]
for thread in threads: thread.start()
try:
    stop.wait(args.idle)
    phase = 'warmup'
    stop.wait(args.warmup)
    phase = 'drain'
    while not all(event.is_set() for event in drained):
        if stop.wait(0.01):
            break
    if not stop.is_set():
        subprocess.run([str(Path(__file__).with_name('snapshot.sh')), str(args.output / 'before')], check=True)
        start_time = time.time()
        start_tick = time.monotonic()
        phase = 'measured'
        resume.set()
        stop.wait(args.duration)
        phase = 'done'
        seconds = time.monotonic() - start_tick
        end_time = time.time()
finally:
    stop.set()
    resume.set()
    for thread in threads: thread.join()
    for conn in conns: conn.close()
if errors:
    (args.output / 'run.txt').write_text(f'errors={errors}\n')
    raise SystemExit(str(errors))
subprocess.run([str(Path(__file__).with_name('snapshot.sh')), str(args.output / 'after')], check=True)
with (args.output / 'latencies.csv').open('w', newline='') as f:
    writer = csv.writer(f); writer.writerow(['type', 'seconds'])
    for kind, values in rows.items(): writer.writerows((kind, value) for value in values)
(args.output / 'run.txt').write_text(f'configured_measured_seconds={args.duration}\nstart_epoch={start_time}\nend_epoch={end_time}\nactual_seconds={seconds}\ncompleted={sum(map(len, rows.values()))}\nerrors={errors}\n')
