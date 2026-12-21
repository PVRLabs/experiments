#!/usr/bin/env bash
set -euo pipefail
bundle=$(cd "$(dirname "$0")" && pwd)
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -f "$bundle/fixture.sql"
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d experiment -c "SELECT count(*), min(id), max(id), sum(bucket), sum(length(payload)) FROM items"
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d experiment -c "SELECT has_table_privilege('experiment', 'items', 'SELECT,INSERT,UPDATE,DELETE') AS table_access, count(*) AS sequences FROM pg_class WHERE relkind = 'S' AND relnamespace = 'public'::regnamespace"
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d postgres -c 'ALTER DATABASE experiment RENAME TO experiment_template'
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d postgres -c 'ALTER DATABASE experiment_template WITH ALLOW_CONNECTIONS false'
