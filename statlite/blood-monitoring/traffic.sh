#!/bin/sh
set -eu
base=http://127.0.0.1:8545
request() {
    expected=$1
    shift
    actual=$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' "$@")
    [ "$actual" = "$expected" ] || { echo "Expected $expected, got $actual" >&2; exit 1; }
}
i=1
while [ "$i" -le "${1:-60}" ]; do
    request 303 -H 'Sec-Fetch-Site: same-origin' -d "title=Task+$i" "$base/todos"
    request 200 "$base/?nojs=1"
    request 200 "$base/active?nojs=1"
    if [ $((i % 3)) = 0 ]; then request 404 "$base/missing"; fi
    if [ $((i % 5)) = 0 ]; then request 403 -d title=blocked "$base/todos"; fi
    sleep 1
    i=$((i + 1))
done
curl -fsS "$base/statlite/metrics"
