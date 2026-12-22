import json
import math
import sys
from pathlib import Path
from statistics import mean, median

record = Path(sys.argv[1])
archive = json.loads(record.read_text()) if record.is_file() else None
root = Path("results/raw") / sys.argv[1]


def read(name):
    if archive is not None:
        return archive[name]
    return json.loads((root/(name+".json")).read_text())


def run(label):
    d = read(label)
    if not sys.argv[1].startswith("pilot"):
        assert len(d["requests"]) == 2400 and len(d["samples"]) == 121
    samples = d["samples"]
    idle = read(label+"idle")["samples"]
    a,b = samples[0],samples[-1]
    assert all(len(s["workers"])==2 and not s["swap"] and not any(s["events"].values())
               for s in idle+read(label+"warm")["samples"]+samples)
    row = {}
    for key in ("app","stat"):
        row[key+" idle"] = median(s[key][0] for s in idle)
        row[key+" median"] = median(s[key][0] for s in samples)
        row[key+" peak"] = max(s[key][0] for s in samples)
        row[key+" RSS"] = median(s[key][1] for s in samples)
        row[key+" CPU %"] = 100*(b[key][2]-a[key][2])/(b["t"]-a["t"])
    for metric,values in (("total",[s["app"][0]+s["stat"][0] for s in samples]),
                          ("VM",[s["vm"] for s in samples])):
        row[metric+" median"] = median(values)
        row[metric+" peak"] = max(values)
    row["combined CPU %"] = row["app CPU %"]+row["stat CPU %"]
    row["VM busy %"] = 100*(1-(b["cpu"][1]-a["cpu"][1])/(b["cpu"][0]-a["cpu"][0]))
    lat = sorted(r[3] for r in d["requests"] if r[3]!=None)
    row["RPS"] = len(lat)/(d["end"]-d["start"])
    row["mean ms"] = mean(lat)
    for p in (95,99):
        row[f"p{p} ms"] = lat[math.ceil(len(lat)*p/100)-1]
    row["unexpected"] = sum(r[1]!=200 for r in d["requests"])
    raw = read(label+"raw") if label[-1]!="A" else {"size":0,"files":{}}
    row["payload B"] = raw["size"]
    row["files KiB"] = sum(v[0] for v in raw["files"].values())/1024
    row["allocated KiB"] = sum(v[1] for v in raw["files"].values())/1024
    return row


labels = [str(i)+mode for i,mode in enumerate("ABCCBA")]
if sys.argv[1].startswith("pilot"):
    labels = labels[:3]
rows = {label:run(label) for label in labels}
if "--csv" in sys.argv:
    import csv
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow(["order","run","configuration","requests",*next(iter(rows.values()))])
    for i,(label,row) in enumerate(rows.items(),1):
        writer.writerow([i,label,label[-1],len(read(label)["requests"]),*row.values()])
    sys.exit()
keys = next(iter(rows.values()))
for mode in "ABC":
    group = [v for k,v in rows.items() if k.endswith(mode)]
    if group:
        rows[mode] = {k:mean(r[k] for r in group) for k in keys}
print("|Metric|"+"|".join(rows)+"|")
print("|---|"+"---:|"*len(rows))
for key in keys:
    print("|"+key+"|"+"|".join(f"{r[key]:.3f}" for r in rows.values())+"|")
if "C" in rows:
    print("\n|Comparison|Median total MiB|Relative|CPU points|\n|---|---:|---:|---:|")
    for left,right in ("AB","BC","AC"):
        a,b = rows[left],rows[right]
        change = b["total median"]-a["total median"]
        print(f'|{right} vs {left}|{change:+.3f}|{change/a["total median"]:+.2%}|{b["combined CPU %"]-a["combined CPU %"]:+.3f}|')
