import uuid
from importlib import import_module
from unittest.mock import Mock, call

import pytest

from errors import ProcessingError


@pytest.fixture
def worker(monkeypatch, tmp_path):
    database_url = "postgresql+psycopg2://localhost/test"
    for key, value in {
        "DATABASE_URL_SYNC": database_url,
        "S3_ENDPOINT": "http://localhost:3900",
        "S3_ACCESS_KEY": "test",
        "S3_SECRET_KEY": "test",
        "S3_BUCKET": "test",
    }.items():
        monkeypatch.setenv(key, value)
    monkeypatch.setattr(import_module("config"), "DATABASE_URL_SYNC", database_url)
    worker = import_module("tasks.process_audio")
    monkeypatch.setattr(worker.config, "WORK_DIR", str(tmp_path))
    return worker


@pytest.mark.parametrize("project_exists", [True, False])
def test_validates_download_before_storage_and_removes_source_if_deleted(worker, monkeypatch, tmp_path, project_exists):
    project_id = uuid.uuid4()
    url = "https://example.com/song.mp3"
    source = tmp_path / str(project_id) / "input.mp3"
    key = f"sources/{project_id}.mp3"
    project = worker.repo.Project(project_id, "processing", "htdemucs", None, url, key, None, None)

    calls = Mock()
    calls.check.return_value = 120
    calls.set_key.return_value = project_exists
    calls.separate.return_value = {"vocals": source}
    calls.ready.return_value = True
    monkeypatch.setattr(worker.repo, "get_project", lambda _: project)
    monkeypatch.setattr(worker.repo, "set_source_file_key", calls.set_key)
    monkeypatch.setattr(worker.repo, "mark_ready", calls.ready)
    monkeypatch.setattr(worker, "download_source", calls.download)
    monkeypatch.setattr(worker, "_check_mp3", calls.check)
    monkeypatch.setattr(worker, "separate", calls.separate)
    monkeypatch.setattr(worker.s3, "download", calls.download_storage)
    monkeypatch.setattr(worker.s3, "upload", calls.upload)
    monkeypatch.setattr(worker.s3, "delete", calls.delete)
    monkeypatch.setattr(worker.s3, "delete_prefix", Mock())

    worker._process(project_id)

    expected = [
        call.download(url, source, worker.config.MAX_UPLOAD_MB),
        call.check(source),
        call.upload(source, key),
        call.set_key(project_id, key),
    ]
    if project_exists:
        stem_key = f"stems/{project_id}/vocals.mp3"
        expected += [
            call.separate(source, source.parent / "out", "htdemucs"),
            call.upload(source, stem_key),
            call.ready(project_id, 120, {"vocals": stem_key}),
        ]
    else:
        expected.append(call.delete(key))
    assert calls.mock_calls == expected


def test_invalid_download_is_reported_as_project_error(worker, monkeypatch):
    project_id = uuid.uuid4()
    project = worker.repo.Project(project_id, "processing", "htdemucs", None,
                                  "https://example.com/song.mp3", None, None, None)
    download = Mock(side_effect=ProcessingError("Файл слишком большой"))
    failed = Mock()
    upload = Mock()
    monkeypatch.setattr(worker.repo, "get_project", lambda _: project)
    monkeypatch.setattr(worker.repo, "mark_error", failed)
    monkeypatch.setattr(worker, "download_source", download)
    monkeypatch.setattr(worker.s3, "upload", upload)
    monkeypatch.setattr(worker.s3, "delete_prefix", Mock())

    worker._process(project_id)

    failed.assert_called_once_with(project_id, "Файл слишком большой")
    upload.assert_not_called()
