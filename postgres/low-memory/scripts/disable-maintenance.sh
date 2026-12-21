#!/usr/bin/env bash
set -euo pipefail
# Dedicated benchmark guest only. PostgreSQL's own maintenance stays enabled.
for timer in apt-daily.timer apt-daily-upgrade.timer apt-listchanges.timer \
    dpkg-db-backup.timer logrotate.timer man-db.timer e2scrub_all.timer fstrim.timer; do
    if systemctl cat "$timer" >/dev/null 2>&1; then
        systemctl disable --now "$timer"
    fi
done
if systemctl cat systemd-tmpfiles-clean.timer >/dev/null 2>&1; then
    systemctl mask --now systemd-tmpfiles-clean.timer
fi
if systemctl cat unattended-upgrades.service >/dev/null 2>&1; then
    systemctl disable --now unattended-upgrades.service
fi
printf 'APT::Periodic::Enable "0";\n' > /etc/apt/apt.conf.d/99benchmark-no-periodic
