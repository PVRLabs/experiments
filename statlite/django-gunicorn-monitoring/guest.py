import json, os, signal, sqlite3, subprocess, sys, tempfile, time, urllib.request
from pathlib import Path

home = Path.cwd()
bin_dir = Path.home() / "django-experiment-venv/bin"
app = stat = None


def workers():
    return list(map(int, Path(f"/proc/{app.pid}/task/{app.pid}/children").read_text().split()))


def group(ids):
    pss = rss = ticks = 0
    for pid in ids:
        root = Path(f"/proc/{pid}")
        mem = dict(line.split()[:2] for line in (root/"smaps_rollup").read_text().splitlines())
        pss += int(mem["Pss:"])
        rss += int(mem["Rss:"])
        ticks += sum(map(int, (root/"stat").read_text().split()[13:15]))
    return [pss/1024, rss/1024, ticks/os.sysconf("SC_CLK_TCK")]


def sample():
    mem = dict(line.split()[:2] for line in Path("/proc/meminfo").read_text().splitlines())
    cpu = list(map(int, Path("/proc/stat").read_text().splitlines()[0].split()[1:9]))
    return dict(t=time.time(), master=app.pid if app else None, workers=workers() if app else [],
                app=group([app.pid]+workers() if app else []), stat=group([stat.pid] if stat else []),
                vm=(int(mem["MemTotal:"])-int(mem["MemAvailable:"]))/1024,
                swap=int(mem["SwapTotal:"]), cpu=[sum(cpu), cpu[3]],
                events={k:int(v) for k,v in map(str.split,Path("/proc/vmstat").read_text().splitlines())
                        if k in ("oom_kill","pswpin","pswpout")})


def stop(proc):
    if proc:
        proc.terminate()
        proc.wait(timeout=35)


try:
    for cmd in map(str.strip, sys.stdin):
        result = None
        if cmd in ("A","B","C"):
            os.chdir(tempfile.mkdtemp())
            db = sqlite3.connect("items.sqlite")
            db.executescript("CREATE TABLE items(id INTEGER PRIMARY KEY,name TEXT); INSERT INTO items VALUES(1,'book');")
            db.close()
            mp = Path(tempfile.mkdtemp(dir=".")).resolve()
            env = dict(os.environ, PYTHONPATH=str(home))
            if cmd != "A":
                env["PROMETHEUS_MULTIPROC_DIR"] = str(mp)
            app = subprocess.Popen([bin_dir/"gunicorn","-c",home/"hooks.py","app:application"],env=env,stdout=sys.stderr)
            time.sleep(2)
        elif cmd.startswith("monitor"):
            Path("statlite.yaml").write_text((home/"statlite.yaml").read_text().replace("30s",cmd.split()[1]))
            stat = subprocess.Popen([home/"djstat"],stdout=sys.stderr)
            time.sleep(1)
            assert stat.poll() is None
        elif cmd == "raw":
            body = urllib.request.urlopen("http://127.0.0.1:8001/metrics").read()
            result = dict(t=time.time(), body=body.decode(), size=len(body), directory=str(mp),
                          files={p.name:[p.stat().st_size,p.stat().st_blocks*512] for p in mp.iterdir()})
        elif cmd == "replace":
            old = workers()
            os.kill(old[0],signal.SIGTERM)
            result = [time.time(),old[0]]
        elif cmd in ("end","down"):
            stop(app)
            app = None
            if cmd == "end":
                stop(stat)
                stat = None
        elif cmd == "sample":
            result = sample()
        print(json.dumps(result),flush=True)
finally:
    stop(app)
    stop(stat)
