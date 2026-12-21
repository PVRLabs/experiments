#!/usr/bin/env bash
set -euo pipefail
export DEBIAN_FRONTEND=noninteractive
systemctl disable --now apt-daily.timer apt-daily-upgrade.timer
if systemctl cat unattended-upgrades.service >/dev/null 2>&1; then
    systemctl disable --now unattended-upgrades.service
fi
if [[ -e /etc/update-motd.d/90-updates-available ]]; then
    chmod -x /etc/update-motd.d/90-updates-available
fi
printf 'APT::Periodic::Enable "0";\n' > /etc/apt/apt.conf.d/99benchmark-no-periodic
apt-get update
apt-get install -y curl ca-certificates gnupg python3-psycopg2
install -d /usr/share/postgresql-common/pgdg
curl -fsSL https://www.postgresql.org/media/keys/ACCC4CF8.asc | gpg --dearmor -o /usr/share/postgresql-common/pgdg/apt.postgresql.org.gpg
. /etc/os-release
printf 'deb [signed-by=/usr/share/postgresql-common/pgdg/apt.postgresql.org.gpg] https://apt.postgresql.org/pub/repos/apt %s-pgdg main\n' "$VERSION_CODENAME" > /etc/apt/sources.list.d/pgdg.list
apt-get update
apt-get install -y postgresql-19
