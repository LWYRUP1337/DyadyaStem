import functools
import os
import sys
from pathlib import Path

import boto3
from botocore.config import Config

import config
import s3


@functools.lru_cache(maxsize=1)
def _public_client():
    return boto3.client(
        "s3",
        endpoint_url=os.environ.get("S3_PUBLIC_ENDPOINT", "http://localhost:3900"),
        aws_access_key_id=config.S3_ACCESS_KEY,
        aws_secret_access_key=config.S3_SECRET_KEY,
        region_name=config.S3_REGION,
        config=Config(signature_version="s3v4", s3={"addressing_style": "path"}),
    )


def presign(key: str, expires: int = 3600) -> str:
    return _public_client().generate_presigned_url(
        "get_object", Params={"Bucket": config.S3_BUCKET, "Key": key}, ExpiresIn=expires
    )


def ls(prefix: str = "") -> None:
    objects = list(s3.list_objects(prefix))
    for obj in objects:
        print(f"{obj['Key']:<70} {obj['Size'] / 1024 / 1024:.2f} MB")
    print(f"всего объектов: {len(objects)}")


def get(key: str, dest: str) -> None:
    s3.download(key, Path(dest))
    print(f"{key} -> {dest}")


def url(key: str) -> None:
    print(presign(key))


def links(project_id: str) -> None:
    for obj in s3.list_objects(s3.stems_prefix(project_id)):
        print(f"{Path(obj['Key']).stem}: {presign(obj['Key'])}")


if __name__ == "__main__":
    command, *args = sys.argv[1:] or ["ls"]
    {"ls": ls, "get": get, "url": url, "links": links}[command](*args)
