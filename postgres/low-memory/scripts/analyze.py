#!/usr/bin/python3
import csv
import json
import statistics
import sys
from pathlib import Path
p = Path(sys.argv[1])
with (p / 'memory.csv').open() as f: samples = list(csv.DictReader(f))
with (p / 'latencies.csv').open() as f: latencies = list(csv.DictReader(f))
run = (p / 'run.txt').read_text()
meta = dict(line.split('=', 1) for line in run.splitlines())
duration = float(meta['actual_seconds'])
start, end = float(meta['start_epoch']), float(meta['end_epoch'])
measured = [r for r in samples if r['phase'] == 'measured']
times = [start, *(float(r['timestamp']) for r in measured), end]
if (not measured or duration < float(meta['configured_measured_seconds']) or
        len(measured) < int(duration * .9) or
        any(not 0 <= y - x <= 2 for x, y in zip(times, times[1:])) or
        any(int(r['pss_kib']) <= 0 or int(r['rss_kib']) <= 0 for r in measured)):
    sys.exit('invalid measured memory coverage')
if not latencies or len(latencies) != int(meta['completed']) or meta['errors'] != '[]':
    sys.exit('invalid workload results')
for phase in ('idle', 'measured'):
    data = [int(r['pss_kib']) for r in samples if r['phase'] == phase]
    print(f'{phase}: samples={len(data)} pss_median_kib={statistics.median(data) if data else "missing"} pss_peak_kib={max(data) if data else "missing"}')
    available = [int(r['mem_available_kib']) for r in samples if r['phase'] == phase]
    if available: print(f'{phase}: mem_available_min_kib={min(available)}')
    driver = [int(r['driver_rss_kib']) for r in samples if r['phase'] == phase and r.get('driver_rss_kib')]
    if driver: print(f'{phase}: driver_rss_peak_kib={max(driver)}')
for kind in ('point', 'range', 'aggregate', 'update', 'delete'):
    values = sorted(float(r['seconds']) * 1000 for r in latencies if r['type'] == kind)
    def percentile(p): return values[max(0, __import__('math').ceil(p * len(values)) - 1)] if values else 'missing'
    print(f'{kind}: count={len(values)} p50_ms={percentile(.5)} p95_ms={percentile(.95)}')
print(run.strip())
print(f'total_throughput_per_second={len(latencies) / duration:.3f}')
def vmstat(name):
    return {line.split()[0]: int(line.split()[1]) for line in (p / f'{name}.vmstat').read_text().splitlines()}

before_vm, after_vm = vmstat('before'), vmstat('after')
if samples:
    print('swap: first/last free_kib, pswpin, pswpout:', [(r['swap_free_kib'], r['pswpin'], r['pswpout']) for r in (samples[0], samples[-1])])
    swapped = any(after_vm[key] > before_vm[key] or int(samples[-1][key]) > int(samples[0][key])
                  for key in ('pswpin', 'pswpout'))
    swapped |= min(int(r['swap_free_kib']) for r in samples) < int(samples[0]['swap_free_kib'])
    print('latency_swap_status=' + ('INVALID: swap activity observed' if swapped else 'no swap activity observed'))

def snapshot(name):
    values = {}
    for line in (p / f'{name}.postgres.csv').read_text().splitlines():
        kind, sep, body = line.partition(',')
        if sep and body.startswith('{'):
            row = json.loads(body)
            if kind == 'io':
                key = (kind, row['backend_type'], row['object'], row['context'])
            else:
                key = (kind,)
            values[key] = row
    return values

before, after = snapshot('before'), snapshot('after')
plans = json.loads((p / 'plans.json').read_text())
def uses_hash(node):
    return (node['Node Type'].startswith('Hash') or node.get('Strategy') in ('Hashed', 'Mixed')
            or any(uses_hash(child) for child in node.get('Plans', [])))
print('representative_hash_plans=', [k for k, v in plans.items() if uses_hash(v[0]['Plan'])])
for kind, field in [('table', 'autovacuum_count'), ('checkpointer', 'num_done')]:
    print('completed', field, after[kind,][field] - before[kind,][field])
for key in sorted(before.keys() & after.keys()):
    first, last = before[key], after[key]
    if first.get('stats_reset') != last.get('stats_reset'):
        sys.exit(f'statistics reset during run {key}')
    delta = {field: value - first[field] for field, value in last.items()
             if isinstance(value, (int, float)) and not isinstance(value, bool)
             and isinstance(first.get(field), (int, float))}
    print('postgres_delta', '/'.join(key), json.dumps(delta, sort_keys=True))

def diskstats(name):
    result = {}
    for line in (p / f'{name}.diskstats').read_text().splitlines():
        fields = line.split()
        if len(fields) >= 14:
            result[fields[2]] = (int(fields[5]), int(fields[9]))
    return result

before_disk, after_disk = diskstats('before'), diskstats('after')
for name in sorted(before_disk.keys() & after_disk.keys()):
    read = after_disk[name][0] - before_disk[name][0]
    written = after_disk[name][1] - before_disk[name][1]
    if read or written: print(f'disk_delta {name}: read_bytes={read * 512} written_bytes={written * 512}')

oom_kills = after_vm['oom_kill'] - before_vm['oom_kill']
print('oom_kill_delta=', oom_kills)
if swapped or oom_kills > 0:
    sys.exit(f'Invalid run (swap activity={swapped}, OOM kills={oom_kills})')
