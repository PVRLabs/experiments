#!/usr/bin/env bash
# Run from a staged recipe on the Linux guest after compiling and copying runtime jars.
set -euo pipefail
cd "$(dirname "$0")/.."
java_bin=${JAVA_BIN:-java}
app_pid=
issuer_pid=
work=$(mktemp -d)
cleanup() {
    if [[ -n "$app_pid" ]]; then kill "$app_pid" 2>/dev/null || true; wait "$app_pid" || true; fi
    if [[ -n "$issuer_pid" ]]; then kill "$issuer_pid" 2>/dev/null || true; wait "$issuer_pid" || true; fi
    rm -r -- "$work"
}
trap cleanup EXIT

[[ $(nproc) == 1 && $(awk '/^SwapTotal:/ {print $2}' /proc/meminfo) == 0 ]]
storage_pattern='^(ext2|ext3|ext4|xfs|btrfs|f2fs|zfs)$'
for directory in /tmp /var/tmp "$PWD" "$work"; do
    findmnt -n -o FSTYPE -T "$directory" | grep -Eq "$storage_pattern"
done
printf '# %s\n' "$(uname -srmo)"
grep -E '^(PRETTY_NAME)=' /etc/os-release
grep -E '^(MemTotal|MemAvailable|SwapTotal):' /proc/meminfo
"$java_bin" -version 2>&1
printf '# App JVM options: -Xlog:gc (collector selection logged, otherwise JVM defaults)\n'
printf '# JVM environment overrides: %s\n' "${JAVA_TOOL_OPTIONS:-}${JDK_JAVA_OPTIONS:-}${_JAVA_OPTIONS:-}"
printf '# Dependencies: '
printf '%s ' target/footprint-lib/*.jar | sed 's|target/footprint-lib/||g'
printf '\n'

cp_all=target/classes:target/test-classes
cp_baseline=$cp_all
for jar in target/footprint-lib/*.jar; do
    cp_all+=:$jar
    case "$jar" in
        */nimbus-jose-jwt-*) ;;
        *) cp_baseline+=:$jar ;;
    esac
done

umask 077
"$java_bin" -Xmx32m -cp "$cp_all" pvrlabs.experiments.oauth2.LocalIssuer 19091 "$work/token" \
    >"$work/issuer.log" 2>&1 &
issuer_pid=$!
for attempt in {1..60}; do
    if [[ -s "$work/token" ]] && curl -fsS --max-time 1 http://127.0.0.1:19091/jwks >/dev/null 2>&1; then break; fi
    kill -0 "$issuer_pid"
    sleep .25
done
test -s "$work/token"

export OAUTH2_ISSUER=https://test-issuer.example
export OAUTH2_AUDIENCE=https://reports.example
export OAUTH2_JWKS_URL=http://127.0.0.1:19091/jwks
export OAUTH2_JWS_ALGORITHM=RS256
export PORT=19090

printf 'mode,run,rss_kib,guest_available_kib\n'
for trial in baseline:1 jwt:1 jwt:2 baseline:2; do
    mode=${trial%:*}
    classpath=$cp_all
    if [[ "$mode" == baseline ]]; then classpath=$cp_baseline; fi
    "$java_bin" -Xlog:gc -cp "$classpath" pvrlabs.experiments.oauth2.FootprintLauncher "$mode" \
        >"$work/app.log" 2>&1 &
    app_pid=$!
    for attempt in {1..60}; do
        if curl -fsS --max-time 1 "http://127.0.0.1:$PORT/public" >/dev/null 2>&1; then break; fi
        kill -0 "$app_pid"
        sleep .25
    done
    for request in {1..3}; do
        response=$(curl -fsS --max-time 5 -H "Authorization: Bearer $(cat "$work/token")" \
            "http://127.0.0.1:$PORT/protected")
        test "$response" = authenticated
    done
    sleep 5
    rss=$(awk '/^VmRSS:/ {print $2}' "/proc/$app_pid/status")
    available=$(awk '/^MemAvailable:/ {print $2}' /proc/meminfo)
    [[ "$rss" =~ ^[0-9]+$ && "$available" =~ ^[0-9]+$ ]]
    printf '%s,%s,%s,%s\n' "$mode" "${trial#*:}" "$rss" "$available"
    grep -m 1 '\[gc\] Using' "$work/app.log" | sed 's/^/# /'
    kill "$app_pid"
    wait "$app_pid" || [[ $? == 143 ]]
    app_pid=
done
