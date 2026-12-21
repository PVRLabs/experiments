#!/usr/bin/env bash
set -euo pipefail
bundle=$(cd "$(dirname "$0")" && pwd)
variant=${1:?a or b}
out=${2:?new output directory}
warmup=${3:-20}
duration=${4:-80}
case "$variant" in a|b) ;; *) exit 2 ;; esac
mkdir "$out"
date -u +%FT%TZ > "$out/start.time"
install -m 644 "$bundle/$variant.conf" /etc/postgresql/19/main/conf.d/experiment.conf
systemctl restart postgresql@19-main
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d postgres > "$out/reset.txt" <<'SQL'
DROP DATABASE IF EXISTS experiment;
CREATE DATABASE experiment TEMPLATE experiment_template OWNER experiment;
SQL
sudo -u postgres psql -X -A -v ON_ERROR_STOP=1 -d experiment -c "SELECT reltuples::bigint AS estimated_rows, pg_total_relation_size(oid) AS bytes FROM pg_class WHERE oid = 'items'::regclass" > "$out/rows.txt"
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d experiment -c "SELECT name, setting, unit, source FROM pg_settings WHERE name IN ('max_connections','superuser_reserved_connections','jit','max_parallel_workers_per_gather','max_parallel_workers','shared_buffers','work_mem','maintenance_work_mem','autovacuum_max_workers','autovacuum_worker_slots','autovacuum_max_parallel_workers','autovacuum_work_mem','hash_mem_multiplier','wal_buffers','io_method','io_min_workers','io_max_workers','fsync','autovacuum','wal_level') ORDER BY name" > "$out/settings.txt"
"$bundle/driver.py" "$out/samples" --idle 0 --warmup "$warmup" --duration "$duration"
"$bundle/analyze.py" "$out/samples" > "$out/summary.txt"
date -u +%FT%TZ > "$out/end.time"
