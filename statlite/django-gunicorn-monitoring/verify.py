import json
import re
import sys
from collections import Counter
from datetime import datetime, timezone
from pathlib import Path
from statistics import median

record = Path(sys.argv[1])
archive = json.loads(record.read_text()) if record.is_file() else None
root = Path("results/raw") / sys.argv[1]


def read(name):
    if archive is not None:
        return archive[name]
    return json.loads((root/(name+".json")).read_text())


def utc(t):
    return datetime.fromtimestamp(t,timezone.utc).isoformat(timespec="milliseconds")


def counters(raw):
    return Counter({int(code):int(float(n)) for code,n in re.findall(
        r'^django_http_responses_total_by_status_total\{status="(\d+)"\} (\S+)',raw["body"],re.M)})


points = read("downseries")["points"]
expected = Counter(r[1] for r in read("seed"))
seed = read("seedraw")
assert counters(seed)==counters(read("repeat"))==expected
print("|Phase|Start UTC|End UTC|Points with counts|Median interval mean ms|Cumulative exporter 200/404/500|Worker responses|")
print("|---|---|---|---:|---:|---|---|")
for name in ("normal","slow","recovery","errors","success","replace","stable","down"):
    d = read(name)
    assert all(s["swap"]==0 and not any(s["events"].values()) for s in d["samples"])
    polls = [p for p in points if d["start"]<=datetime.fromisoformat(p["timestamp"]).timestamp()<d["end"] and p["requests"]!=None]
    latency = [p["average_latency_seconds"]*1000 for p in polls if p["average_latency_seconds"]!=None]
    workers = Counter()
    for route,status,pid,_ in d["requests"]:
        if not isinstance(status,int):
            print("Transport failure",name,route,status,file=sys.stderr)
            continue
        assert status=={"missing":404,"error":500}.get(route,200)
        expected[status]+=1
        if pid:
            workers[pid]+=1
    if name!="down":
        raw = read(name+"raw")
        assert counters(raw)==expected and raw["directory"]==seed["directory"]
        assert float(re.search(r'^django_http_requests_latency_including_middlewares_seconds_count (\S+)',raw["body"],re.M)[1])==sum(expected.values())
        assert len(polls)>=3
    print(f'|{name}|{utc(d["start"])}|{utc(d["end"])}|{len(polls)}|{median(latency) if latency else float("nan"):.3f}|{"/".join(str(expected[i]) for i in (200,404,500))}|{dict(workers)}|')
print()
print("\n```text")
print("Series sums after seed", {k:sum(p[k] or 0 for p in points) for k in ("requests","http_404","http_4xx","http_5xx")})
print("Worker TERM",read("signal"),utc(read("signal")[0]))
for name in ("success","replace","stable"):
    s = read(name)["samples"][-1]
    print(name,s["master"],s["workers"],sum(v[0] for v in read(name+"raw")["files"].values()))

status = read("downsummary")["targets"][0]["status"]
print("Consecutive failed polls", status["consecutive_poll_failures"])
print("```")
assert status["consecutive_poll_failures"] >= 1
before = read("success")["samples"][-1]
after = read("replace")["samples"][-1]
assert before["master"] == after["master"]
assert set(before["workers"]) - set(after["workers"]) == {read("signal")[1]}
assert len(after["workers"]) == 2
if archive is not None:
    assert [before["master"],before["workers"],after["workers"]] == [1484,[1486,1487],[1487,1600]]
    assert status["consecutive_poll_failures"] == 4
    assert [sum(p[k] or 0 for p in points) for k in ("requests","http_404","http_4xx","http_5xx")] == [8237,12,12,120]
    assert sum(expected.values()) == 8404
