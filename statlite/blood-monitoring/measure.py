"""Run in the Linux blood-web root with two absolute executable paths."""
from pathlib import Path
import signal
import subprocess
import sys
import tempfile
import time
import urllib.request


def timed_out(signum, frame):
    raise TimeoutError("Todo did not pass its health check within five seconds")


def measure(binary, folder):
    port_file = Path(folder, "port")
    start = time.perf_counter()
    proc = subprocess.Popen([binary, "--db", str(Path(folder, "data.db")),
                             "--port", "0", "--port-file", str(port_file)])
    try:
        signal.alarm(5)
        while True:
            if proc.poll() is not None:
                raise RuntimeError(f"{binary} exited with {proc.returncode}")
            if port_file.exists():
                port = port_file.read_text().strip()
                if port:
                    break
            time.sleep(0.001)
        with urllib.request.urlopen(f"http://127.0.0.1:{int(port)}/__health", timeout=5) as r:
            if r.read() != b"ok":
                raise RuntimeError("unexpected health response")
        signal.alarm(0)
        elapsed = (time.perf_counter() - start) * 1000
        time.sleep(2)
        status = Path(f"/proc/{proc.pid}/status").read_text()
        rss = int(status.split("VmRSS:")[1].split()[0])
        return round(elapsed, 2), rss
    finally:
        signal.alarm(0)
        proc.terminate()
        try:
            proc.wait(timeout=2)
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait()


if __name__ == "__main__":
    signal.signal(signal.SIGALRM, timed_out)
    for run in range(4):
        for binary in sys.argv[1:][::1 if run % 2 == 0 else -1]:
            with tempfile.TemporaryDirectory(dir=".") as folder:
                print(run, binary, *measure(binary, folder), flush=True)
