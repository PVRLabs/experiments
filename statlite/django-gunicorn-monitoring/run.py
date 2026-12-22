import concurrent.futures as futures
import http.client
import json
from pathlib import Path
import subprocess
import sys
import time

out = Path("results/raw") / sys.argv[1]
out.mkdir(parents=True)
vm = "statlite-django-experiment"
ssh = subprocess.Popen(["ssh","-S","none","-F",str(Path.home()/".lima"/vm/"ssh.config"),
    "-o","ExitOnForwardFailure=yes","-L","127.0.0.1:18000:127.0.0.1:8000",
    "-L","127.0.0.1:29091:127.0.0.1:9090","lima-"+vm,"cd django-run && python3 guest.py"],
    stdin=subprocess.PIPE,stdout=subprocess.PIPE,text=True)


def ask(cmd):
    print(cmd,file=ssh.stdin,flush=True)
    return json.loads(ssh.stdout.readline())


def request(route):
    start = time.monotonic()
    c = http.client.HTTPConnection("127.0.0.1",18000,timeout=4)
    try:
        c.request("GET","/"+route)
        r = c.getresponse()
        r.read()
        return [route,r.status,r.getheader("X-Worker-PID"),round(1000*(time.monotonic()-start),3)]
    except OSError as exc:
        return [route,str(exc),None,None]
    finally:
        c.close()


def save(name,data):
    (out/(name+".json")).write_text(json.dumps(data,indent=1))


def phase(name,seconds,traffic=True):
    print(name,time.time(),flush=True)
    data = dict(start=time.time(),samples=[],seconds=seconds)
    start = time.monotonic()
    pending = []
    with futures.ThreadPoolExecutor(8) as pool:
        for i in range(seconds*20+1):
            time.sleep(max(0,start+i/20-time.monotonic()))
            if i%20 == 0:
                data["samples"].append(ask("sample"))
            if i == seconds*20:
                break
            if traffic:
                route = "db" if i%5==4 else "ok"
                if name=="slow" and i%4==0:
                    route="slow"
                if name=="errors":
                    if i%10==0:
                        route="error"
                    elif i%100==1:
                        route="missing"
                pending.append(pool.submit(request,route))
    data.update(end=time.time(),requests=[f.result() for f in pending])
    save(name,data)
    return data


def bench(pilot):
    for i,mode in enumerate("ABC" if pilot else "ABCCBA"):
        label = str(i)+mode
        ask(mode)
        assert request("ok")[1]==200
        if mode=="C":
            ask("monitor 30s")
        phase(label+"idle",3 if pilot else 30,False)
        phase(label+"warm",3 if pilot else 30)
        d = phase(label,12 if pilot else 120)
        if mode!="A":
            save(label+"raw",ask("raw"))
        ask("end")
        a,b = d["samples"][0],d["samples"][-1]
        busy = 1-(b["cpu"][1]-a["cpu"][1])/(b["cpu"][0]-a["cpu"][0])
        print(label,b["vm"],busy,len(d["requests"])/(d["end"]-d["start"]),flush=True)
        assert all(r[1]==200 for r in d["requests"])
        if pilot:
            assert busy<.85 and b["vm"]<400 and d["end"]-d["start"]<12.5


def demo():
    import urllib.request
    ask("C")
    save("seed",[request(r) for r in ("ok","slow","db","missing","error")])
    save("seedraw",ask("raw"))
    save("repeat",ask("raw"))
    ask("monitor 10s")
    shots = []
    for name in ("normal","slow","recovery","errors","success","replace","stable","down"):
        if name=="replace":
            save("signal",ask("replace"))
        if name=="down":
            ask("down")
        phase(name,40 if name=="down" else 60,name!="down")
        if name!="down":
            save(name+"raw",ask("raw"))
        if name in ("recovery","stable","down"):
            shots.append(subprocess.Popen(["sh","capture.sh",str(out/name)]))
        for endpoint in ("series","summary"):
            url = "http://127.0.0.1:29091/api/"+endpoint+"?target=django&range=1h"
            save(name+endpoint,json.load(urllib.request.urlopen(url)))
    for shot in shots:
        print("capture",shot.wait())
    ask("end")


try:
    if sys.argv[1].startswith("demo"):
        demo()
    else:
        bench(sys.argv[1].startswith("pilot"))
finally:
    ssh.stdin.close()
    ssh.wait()
