import functools
import uuid
from collections.abc import Iterator
from contextlib import contextmanager

import redis
from sqlalchemy import text

import config
from db import engine

MARKER_PREFIX = "dyadyastem:processing:"


@functools.lru_cache(maxsize=1)
def _redis() -> redis.Redis:
    return redis.Redis.from_url(config.REDIS_URL, decode_responses=True)


def _lock_key(project_id: uuid.UUID) -> int:
    return int.from_bytes(project_id.bytes[:8], "big", signed=True)


@contextmanager
def claim(project_id: uuid.UUID) -> Iterator[bool]:
    with engine.connect().execution_options(isolation_level="AUTOCOMMIT") as conn:
        key = _lock_key(project_id)
        if not conn.execute(text("SELECT pg_try_advisory_lock(:key)"), {"key": key}).scalar():
            yield False
            return
        marker = MARKER_PREFIX + str(project_id)
        _redis().set(marker, "1", ex=config.VISIBILITY_TIMEOUT_SEC)
        try:
            yield True
        finally:
            _redis().delete(marker)
            conn.execute(text("SELECT pg_advisory_unlock(:key)"), {"key": key})


def interrupted() -> list[uuid.UUID]:
    return [uuid.UUID(key.removeprefix(MARKER_PREFIX)) for key in _redis().scan_iter(MARKER_PREFIX + "*")]
