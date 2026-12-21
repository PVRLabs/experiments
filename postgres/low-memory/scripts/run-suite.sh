#!/usr/bin/env bash
set -euo pipefail
bundle=$(cd "$(dirname "$0")" && pwd)
out=${1:?new output directory}
warmup=${2:-20}
duration=${3:-80}
swap_devices=$(swapon --noheadings --show=NAME)
if [[ -n $swap_devices ]]; then
    printf 'Swap must be disabled before running the suite: %s\n' "$swap_devices" >&2
    exit 1
fi
mkdir "$out"
start=$(date +%s)
order=$(python3 -c "import secrets; print(secrets.choice(('abba','baab')))")
printf '%s\n' "$order" > "$out/order.txt"
status=0
timeout --kill-after=2s 478s bash -eu -c '
bundle=$1 out=$2 order=$3 warmup=$4 duration=$5
for i in 0 1 2 3; do
    variant=${order:$i:1}
    "$bundle/run-variant.sh" "$variant" "$out/run-$((i+1))-$variant" "$warmup" "$duration"
done
' suite "$bundle" "$out" "$order" "$warmup" "$duration" || status=$?
end=$(date +%s)
printf 'elapsed_seconds=%s\n' "$((end-start))" > "$out/elapsed.txt"
printf '%s\n' "$status" > "$out/exit-status.txt"
exit "$status"
