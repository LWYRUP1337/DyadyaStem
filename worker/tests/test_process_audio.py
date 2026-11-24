from contextlib import contextmanager
from dataclasses import replace
from types import SimpleNamespace
from unittest.mock import Mock, call
from uuid import uuid4

import pytest
from celery.exceptions import Retry, SoftTimeLimitExceeded
from mutagen import MutagenError
from redis.exceptions import ConnectionError as RedisConnectionError

import repo
from errors import ProcessingError
from tasks import process_audio as worker


@pytest.fixture
def processing(monkeypatch, tmp_path, project_id):
    source = repo.Project(
        project_id, repo.PROCESSING, "htdemucs", None, None,
        f"sources/{project_id}.mp3", None, None,
    )
    objects = {source.source_file_key: b"source", worker.s3.stem_key(project_id, "stale"): b"stale"}
    events = []

    def delete_prefix(prefix):
        events.append("clean")
        for key in tuple(objects):
            if key.startswith(prefix):
                del objects[key]

    def download(key, destination):
        events.append("download")
        destination.write_bytes(objects[key])

    def upload(path, key):
        objects[key] = path.read_bytes()

    monkeypatch.setattr(worker.config, "WORK_DIR", str(tmp_path))
    monkeypatch.setattr(worker.config, "MAX_DURATION_SEC", 600)
    monkeypatch.setattr(worker.repo, "get_project", Mock(return_value=source))
    monkeypatch.setattr(worker.repo, "mark_ready", Mock(return_value=True))
    monkeypatch.setattr(worker.repo, "mark_error", Mock(return_value=True))
    monkeypatch.setattr(worker.s3, "delete_prefix", Mock(side_effect=delete_prefix))
    monkeypatch.setattr(worker.s3, "download", Mock(side_effect=download))
    monkeypatch.setattr(worker.s3, "upload", Mock(side_effect=upload))
    monkeypatch.setattr(worker, "MP3", Mock(return_value=SimpleNamespace(info=SimpleNamespace(length=20.2))))
    return SimpleNamespace(source=source, objects=objects, events=events, work_dir=tmp_path / str(project_id))


@pytest.mark.parametrize(
    ("model", "stems"),
    [
        ("htdemucs", ("bass", "drums", "other", "vocals")),
        ("htdemucs_6s", ("bass", "drums", "guitar", "other", "piano", "vocals")),
    ],
)
def test_process_replaces_stale_stems_and_marks_ready(processing, monkeypatch, project_id, model, stems):
    worker.repo.get_project.return_value = replace(processing.source, model=model)

    def separate(source, output, selected_model):
        assert selected_model == model
        assert source.read_bytes() == b"source"
        output.mkdir()
        paths = {stem: output / f"{stem}.mp3" for stem in stems}
        for stem, path in paths.items():
            path.write_bytes(stem.encode())
        return paths

    monkeypatch.setattr(worker, "separate", separate)
    worker._process(project_id)

    keys = {stem: worker.s3.stem_key(project_id, stem) for stem in stems}
    worker.repo.mark_ready.assert_called_once_with(project_id, 20, keys)
    assert processing.events == ["clean", "download"]
    assert processing.objects == {
        processing.source.source_file_key: b"source",
        **{key: stem.encode() for stem, key in keys.items()},
    }
    assert not processing.work_dir.exists()


@pytest.mark.parametrize("status", [None, "ready", "error"])
def test_skips_missing_or_completed_project(processing, project_id, status):
    worker.repo.get_project.return_value = replace(processing.source, status=status) if status else None
    worker._process(project_id)
    worker.s3.delete_prefix.assert_not_called()
    worker.s3.download.assert_not_called()
    worker.repo.mark_ready.assert_not_called()


def test_removes_uploaded_stems_when_project_disappears(processing, monkeypatch, project_id):
    monkeypatch.setattr(worker, "separate", lambda source, output, model: {"vocals": source})
    worker.repo.mark_ready.return_value = False
    worker._process(project_id)
    assert processing.objects == {processing.source.source_file_key: b"source"}
    assert processing.events == ["clean", "download", "clean"]
    assert not processing.work_dir.exists()


@pytest.mark.parametrize(
    ("error", "message"),
    [
        (ProcessingError("separation failed"), "separation failed"),
        (SoftTimeLimitExceeded(), "заняла слишком много времени"),
    ],
)
def test_processing_failure_marks_error(processing, monkeypatch, project_id, error, message):
    monkeypatch.setattr(worker, "separate", Mock(side_effect=error))
    worker._process(project_id)
    worker.repo.mark_ready.assert_not_called()
    assert worker.repo.mark_error.call_args.args[0] == project_id
    assert message in worker.repo.mark_error.call_args.args[1]
    assert processing.objects == {processing.source.source_file_key: b"source"}
    assert not processing.work_dir.exists()


def test_unexpected_upload_failure_cleans_partial_results(processing, monkeypatch, project_id):
    monkeypatch.setattr(worker, "separate", lambda source, output, model: {"vocals": source, "bass": source})
    original_upload = worker.s3.upload.side_effect

    def upload(path, key):
        if key.endswith("/bass.mp3"):
            raise RuntimeError("upload failed")
        original_upload(path, key)

    worker.s3.upload.side_effect = upload
    worker._process(project_id)
    worker.repo.mark_ready.assert_not_called()
    assert "Внутренняя ошибка" in worker.repo.mark_error.call_args.args[1]
    assert processing.objects == {processing.source.source_file_key: b"source"}
    assert not processing.work_dir.exists()


def test_transient_failure_is_raised_for_celery(processing, project_id):
    worker.s3.download.side_effect = RedisConnectionError("interrupted")
    with pytest.raises(RedisConnectionError):
        worker._process(project_id)
    worker.repo.mark_error.assert_not_called()
    assert not processing.work_dir.exists()


@pytest.mark.parametrize(
    ("source_url", "message"),
    [(None, "нет исходного файла"), ("https://example.com/audio.mp3", "по ссылке пока не поддерживается")],
)
def test_missing_source(processing, source_url, message):
    source = replace(processing.source, source_file_key=None, source_url=source_url)
    with pytest.raises(ProcessingError, match=message):
        worker._fetch_source(source, processing.work_dir)
    worker.s3.download.assert_not_called()


@pytest.mark.parametrize(("seconds", "rounded"), [(0.2, 1), (20.7, 21), (600, 600)])
def test_duration_rounds_to_whole_seconds(processing, seconds, rounded):
    worker.MP3.return_value.info.length = seconds
    assert worker._check_mp3(processing.work_dir / "input.mp3") == rounded


def test_rejects_bad_or_overlong_mp3(processing):
    path = processing.work_dir / "input.mp3"
    worker.MP3.return_value.info.length = 600.1
    with pytest.raises(ProcessingError, match="длиннее 10 минут"):
        worker._check_mp3(path)

    worker.MP3.side_effect = MutagenError("bad header")
    with pytest.raises(ProcessingError, match="повреждён"):
        worker._check_mp3(path)


def test_records_failure_when_cleanup_fails(processing, project_id, caplog):
    worker.s3.delete_prefix.side_effect = RuntimeError("S3 unavailable")
    worker.repo.mark_error.side_effect = RuntimeError("database unavailable")
    worker._fail(project_id, "processing failed")
    worker.repo.mark_error.assert_called_once_with(project_id, "processing failed")
    assert "не удалось записать ошибку" in caplog.text


@contextmanager
def claim_result(claimed):
    yield claimed


@pytest.fixture
def task(monkeypatch):
    monkeypatch.setattr(worker, "recover_interrupted", Mock())
    monkeypatch.setattr(worker, "_process", Mock())
    monkeypatch.setattr(worker, "_fail", Mock())
    monkeypatch.setattr(worker.claims, "claim", Mock(side_effect=lambda _: claim_result(True)))
    monkeypatch.setattr(worker.config, "TASK_RETRY_BASE_DELAY_SEC", 15)
    return worker.app.tasks["process_audio"]


def test_invalid_task_id_does_not_touch_services(task):
    task.run("invalid")
    worker.recover_interrupted.assert_not_called()
    worker.claims.claim.assert_not_called()
    worker._process.assert_not_called()


@pytest.mark.parametrize("claimed", [True, False])
def test_task_uses_lock_to_skip_duplicate(task, project_id, claimed):
    worker.claims.claim.side_effect = lambda _: claim_result(claimed)
    task.run(str(project_id))
    worker.recover_interrupted.assert_called_once_with()
    worker.claims.claim.assert_called_once_with(project_id)
    assert worker._process.call_args_list == ([call(project_id)] if claimed else [])


@pytest.mark.parametrize("exhausted", [False, True])
def test_task_retries_and_reports_exhausted_errors(task, project_id, monkeypatch, exhausted):
    error = RedisConnectionError("unavailable")
    worker._process.side_effect = error
    retry = Mock(return_value=Retry())
    monkeypatch.setattr(task, "retry", retry)
    task.push_request(retries=task.max_retries if exhausted else 2)
    try:
        if exhausted:
            task.run(str(project_id))
        else:
            with pytest.raises(Retry):
                task.run(str(project_id))
    finally:
        task.pop_request()

    if exhausted:
        retry.assert_not_called()
        assert worker._fail.call_args.args[0] == project_id
        assert "временно недоступен" in worker._fail.call_args.args[1]
    else:
        retry.assert_called_once_with(exc=error, countdown=60)
        worker._fail.assert_not_called()


def test_recovery_only_cleans_projects_it_marks_failed(monkeypatch):
    active, abandoned, finished = uuid4(), uuid4(), uuid4()
    monkeypatch.setattr(worker.claims, "interrupted", lambda: [active, abandoned, finished])
    monkeypatch.setattr(worker.claims, "claim", lambda identifier: claim_result(identifier != active))
    mark = Mock(side_effect=[True, False])
    cleanup = Mock()
    monkeypatch.setattr(worker.repo, "mark_error", mark)
    monkeypatch.setattr(worker.s3, "delete_prefix", cleanup)

    worker._recover_on_start()

    assert [args.args[0] for args in mark.call_args_list] == [abandoned, finished]
    cleanup.assert_called_once_with(worker.s3.stems_prefix(abandoned))
