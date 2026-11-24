import os
from unittest.mock import MagicMock, Mock, call

import pytest
from sqlalchemy import create_engine
from sqlalchemy.pool import NullPool

import claims


@pytest.fixture
def redis_client(monkeypatch):
    client = Mock()
    factory = Mock(return_value=client)
    monkeypatch.setattr(claims.redis.Redis, "from_url", factory)
    claims._redis.cache_clear()
    yield client, factory
    claims._redis.cache_clear()


def test_reads_interrupted_project_markers(project_id, redis_client):
    client, factory = redis_client
    client.scan_iter.return_value = [claims.MARKER_PREFIX + str(project_id)]
    assert claims.interrupted() == [project_id]
    assert claims._redis() is client
    factory.assert_called_once_with(claims.config.REDIS_URL, decode_responses=True)
    client.scan_iter.assert_called_once_with(claims.MARKER_PREFIX + "*")


@pytest.mark.parametrize("available", [True, False])
def test_claim_marks_only_owned_lock_and_releases_on_exception(
    monkeypatch, project_id, redis_client, available
):
    client, _ = redis_client
    connection = MagicMock()
    connection.execute.return_value.scalar.return_value = available
    engine = MagicMock()
    connect = engine.connect.return_value
    connect.execution_options.return_value.__enter__.return_value = connection
    monkeypatch.setattr(claims, "engine", engine)
    marker = claims.MARKER_PREFIX + str(project_id)

    with pytest.raises(RuntimeError, match="task failed"):
        with claims.claim(project_id) as acquired:
            assert acquired is available
            raise RuntimeError("task failed")

    connect.execution_options.assert_called_once_with(isolation_level="AUTOCOMMIT")
    sql = [(str(item.args[0]), item.args[1]) for item in connection.execute.call_args_list]
    key = {"key": int.from_bytes(project_id.bytes[:8], "big", signed=True)}
    expected = [("SELECT pg_try_advisory_lock(:key)", key)]
    if available:
        expected.append(("SELECT pg_advisory_unlock(:key)", key))
        assert client.mock_calls == [
            call.set(marker, "1", ex=claims.config.VISIBILITY_TIMEOUT_SEC),
            call.delete(marker),
        ]
    else:
        assert client.mock_calls == []
    assert sql == expected


def test_postgres_rejects_a_second_session_while_claim_is_held(monkeypatch, project_id, redis_client):
    url = os.getenv("WORKER_TEST_POSTGRES_URL")
    if not url:
        pytest.skip("set WORKER_TEST_POSTGRES_URL to a test PostgreSQL database")

    engine = create_engine(url, poolclass=NullPool)
    monkeypatch.setattr(claims, "engine", engine)
    try:
        with claims.claim(project_id) as first:
            assert first
            with claims.claim(project_id) as second:
                assert not second

        with claims.claim(project_id) as after_release:
            assert after_release
    finally:
        engine.dispose()
