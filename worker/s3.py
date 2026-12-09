import functools
import uuid
from collections.abc import Iterator
from pathlib import Path

import boto3
from botocore.config import Config

import config


def source_key(project_id: uuid.UUID) -> str:
    return f"sources/{project_id}.mp3"


def stems_prefix(project_id: uuid.UUID) -> str:
    return f"stems/{project_id}/"


def stem_key(project_id: uuid.UUID, stem: str) -> str:
    return f"{stems_prefix(project_id)}{stem}.mp3"


@functools.lru_cache(maxsize=1)
def _client():
    return boto3.client(
        "s3",
        endpoint_url=config.S3_ENDPOINT,
        aws_access_key_id=config.S3_ACCESS_KEY,
        aws_secret_access_key=config.S3_SECRET_KEY,
        region_name=config.S3_REGION,
        config=Config(
            signature_version="s3v4",
            s3={"addressing_style": "path"},
            retries={"max_attempts": 5, "mode": "standard"},
        ),
    )


def download(key: str, dest: Path) -> None:
    _client().download_file(config.S3_BUCKET, key, str(dest))


def upload(path: Path, key: str) -> None:
    _client().upload_file(str(path), config.S3_BUCKET, key, ExtraArgs={"ContentType": "audio/mpeg"})


def delete(key: str) -> None:
    _client().delete_object(Bucket=config.S3_BUCKET, Key=key)


def list_objects(prefix: str = "") -> Iterator[dict]:
    for page in _client().get_paginator("list_objects_v2").paginate(Bucket=config.S3_BUCKET, Prefix=prefix):
        yield from page.get("Contents", [])


def delete_prefix(prefix: str) -> None:
    for obj in list(list_objects(prefix)):
        delete(obj["Key"])
