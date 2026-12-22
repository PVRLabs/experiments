#!/bin/sh
set -eu
vm=statlite-django-experiment
limactl shell --workdir=/ "$vm" -- sh -c 'mkdir -p "$HOME/django-run"'
limactl copy app.py hooks.py guest.py statlite.yaml ./djstat "$vm:django-run/"
