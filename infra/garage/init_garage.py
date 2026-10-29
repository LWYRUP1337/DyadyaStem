import json
import os
import sys
import time
import urllib.error
import urllib.request

import boto3
from botocore.config import Config

ADMIN_URL = os.environ.get("GARAGE_ADMIN_URL", "http://garage:3903").rstrip("/")
ADMIN_TOKEN = os.environ["GARAGE_ADMIN_TOKEN"]
S3_ENDPOINT = os.environ["S3_ENDPOINT"]
ACCESS_KEY = os.environ["S3_ACCESS_KEY"]
SECRET_KEY = os.environ["S3_SECRET_KEY"]
BUCKET = os.environ["S3_BUCKET"]
REGION = os.environ.get("S3_REGION", "garage")
CORS_ORIGINS = [o.strip() for o in os.environ.get("CORS_ORIGINS", "").split(",") if o.strip()]
CAPACITY = int(os.environ.get("GARAGE_CAPACITY_BYTES", "10000000000"))


def log(msg):
    print(f"[garage-init] {msg}", flush=True)


def fail(msg):
    log(f"ОШИБКА: {msg}")
    sys.exit(1)


def admin(method, path, body=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(
        ADMIN_URL + path,
        data=data,
        method=method,
        headers={"Authorization": f"Bearer {ADMIN_TOKEN}", "Content-Type": "application/json"},
    )
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            raw = resp.read().decode()
            return resp.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        try:
            return e.code, json.loads(raw)
        except ValueError:
            return e.code, raw


def must(result, what, ok=(200, 204)):
    status, payload = result
    if status not in ok:
        fail(f"{what}: HTTP {status}: {payload}")
    return payload


def wait_for_admin():
    for _ in range(60):
        try:
            status, payload = admin("GET", "/v1/status")
            if status == 200:
                return payload
        except (urllib.error.URLError, ConnectionError, TimeoutError):
            pass
        time.sleep(1)
    fail("админ-API Garage не отвечает")


def ensure_layout(node_id):
    layout = must(admin("GET", "/v1/layout"), "чтение раскладки")
    if layout.get("roles"):
        log("раскладка узла уже есть")
        return
    log("назначаю роль узлу и применяю раскладку")
    must(admin("POST", "/v1/layout",
               [{"id": node_id, "zone": "dc1", "capacity": CAPACITY, "tags": ["dev"]}]),
         "обновление раскладки")
    must(admin("POST", "/v1/layout/apply", {"version": layout.get("version", 0) + 1}),
         "применение раскладки")


def ensure_key():
    status, _ = admin("GET", f"/v1/key?id={ACCESS_KEY}")
    if status == 200:
        log("S3-ключ уже есть")
        return
    log("импортирую S3-ключ")
    must(admin("POST", "/v1/key/import",
               {"accessKeyId": ACCESS_KEY, "secretAccessKey": SECRET_KEY, "name": "dyadyastem"}),
         "импорт ключа")


def ensure_bucket():
    status, payload = admin("GET", f"/v1/bucket?globalAlias={BUCKET}")
    if status == 200:
        log("бакет уже есть")
        return payload["id"]
    log(f"создаю бакет {BUCKET}")
    for _ in range(30):
        status, payload = admin("POST", "/v1/bucket", {"globalAlias": BUCKET})
        if status == 200:
            return payload["id"]
        time.sleep(2)
    fail(f"не удалось создать бакет: HTTP {status}: {payload}")


def ensure_permissions(bucket_id):
    must(admin("POST", "/v1/bucket/allow",
               {"bucketId": bucket_id, "accessKeyId": ACCESS_KEY,
                "permissions": {"read": True, "write": True, "owner": True}}),
         "выдача прав ключу")
    log("права ключа выданы")


def ensure_cors():
    s3 = boto3.client(
        "s3",
        endpoint_url=S3_ENDPOINT,
        aws_access_key_id=ACCESS_KEY,
        aws_secret_access_key=SECRET_KEY,
        region_name=REGION,
        config=Config(signature_version="s3v4", s3={"addressing_style": "path"}),
    )
    for attempt in range(10):
        try:
            s3.put_bucket_cors(
                Bucket=BUCKET,
                CORSConfiguration={"CORSRules": [{
                    "AllowedOrigins": [origin],
                    "AllowedMethods": ["GET", "HEAD"],
                    "AllowedHeaders": ["*"],
                    "ExposeHeaders": ["ETag", "Content-Length", "Content-Range", "Accept-Ranges"],
                    "MaxAgeSeconds": 3600,
                } for origin in CORS_ORIGINS]},
            )
            log(f"CORS выставлен для: {', '.join(CORS_ORIGINS)}")
            return
        except Exception as e:
            log(f"CORS пока не выставлен ({e}), попытка {attempt + 1}")
            time.sleep(2)
    fail("не удалось выставить CORS: браузер не сможет скачать дорожки")


def main():
    if not CORS_ORIGINS:
        fail("не задан CORS_ORIGINS")
    status = wait_for_admin()
    node_id = status.get("node")
    if not node_id:
        fail(f"в ответе /v1/status нет id узла: {status}")
    ensure_layout(node_id)
    ensure_key()
    bucket_id = ensure_bucket()
    ensure_permissions(bucket_id)
    ensure_cors()
    log("готово: S3 настроен")


if __name__ == "__main__":
    main()
