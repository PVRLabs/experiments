import os
import time
from django.conf import settings
from django.core.wsgi import get_wsgi_application
from django.http import HttpResponse
from django.urls import path
from django.db import connection

enabled = bool(os.getenv("PROMETHEUS_MULTIPROC_DIR"))
settings.configure(
    SECRET_KEY="local-fixture", ROOT_URLCONF=__name__, ALLOWED_HOSTS=["127.0.0.1"],
    DATABASES={"default": {"ENGINE": "django.db.backends.sqlite3", "NAME": "items.sqlite"}},
    INSTALLED_APPS=["django_prometheus"] if enabled else [],
    MIDDLEWARE=["django_prometheus.middleware.PrometheusBeforeMiddleware",
                "django_prometheus.middleware.PrometheusAfterMiddleware"] if enabled else [],
)


def respond(request, mode):
    body = "ok"
    if mode == "db":
        with connection.cursor() as cursor:
            cursor.execute("SELECT name FROM items WHERE id=1")
            body = cursor.fetchone()[0]
    if mode == "slow":
        time.sleep(.15)
    return HttpResponse(body, status=500 if mode == "error" else 200,
                        headers={"X-Worker-PID": str(os.getpid())})


urlpatterns = [path(m, respond, {"mode": m}, name=m) for m in ("ok", "db", "slow", "error")]
application = get_wsgi_application()
