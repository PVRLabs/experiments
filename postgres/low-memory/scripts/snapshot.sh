#!/usr/bin/env bash
set -euo pipefail
out=${1:?snapshot prefix}
date -u +%FT%TZ > "$out.time"
sudo -u postgres psql -X -A -F, -d experiment -v ON_ERROR_STOP=1 > "$out.postgres.csv" <<'SQL'
SELECT 'database', row_to_json(s) FROM (SELECT datname, blks_read, blks_hit, temp_files, temp_bytes, tup_inserted, tup_updated, tup_deleted, stats_reset FROM pg_stat_database WHERE datname = 'experiment') s;
SELECT 'table', row_to_json(s) FROM (SELECT relname, n_tup_ins, n_tup_upd, n_tup_del, n_dead_tup, autovacuum_count, autoanalyze_count, last_autovacuum FROM pg_stat_user_tables WHERE relname='items') s;
SELECT 'checkpointer', row_to_json(s) FROM (SELECT * FROM pg_stat_checkpointer) s;
SELECT 'wal', row_to_json(s) FROM (SELECT * FROM pg_stat_wal) s;
SELECT 'io', row_to_json(s) FROM (SELECT * FROM pg_stat_io) s;
SQL
cat /proc/diskstats > "$out.diskstats"
cat /proc/vmstat > "$out.vmstat"
