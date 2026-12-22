import os

bind = "127.0.0.1:8000"
workers = threads = 2
worker_class = "gthread"

if os.getenv("PROMETHEUS_MULTIPROC_DIR"):
    from prometheus_client import CollectorRegistry, multiprocess, start_http_server

    def when_ready(server):
        registry = CollectorRegistry()
        multiprocess.MultiProcessCollector(registry)
        start_http_server(8001, addr="127.0.0.1", registry=registry)

    def child_exit(server, worker):
        multiprocess.mark_process_dead(worker.pid)
