import runpy
import sys
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import MagicMock, Mock
from uuid import uuid4

import pytest
import sqlalchemy.orm

import dev_run
import dev_s3
import repo
import s3

WORKER_ROOT = Path(__file__).resolve().parents[1]


@pytest.fixture
def storage_cli(monkeypatch):
    factory = Mock()
    monkeypatch.setattr(dev_s3.boto3, "client", factory)
    dev_s3._public_client.cache_clear()
    yield factory.return_value, factory
    dev_s3._public_client.cache_clear()


def test_presign_uses_public_endpoint(monkeypatch, storage_cli):
    client, factory = storage_cli
    monkeypatch.setenv("S3_PUBLIC_ENDPOINT", "http://public-garage:3900")
    client.generate_presigned_url.return_value = "signed-url"

    assert dev_s3.presign("stem.mp3", 90) == "signed-url"
    client.generate_presigned_url.assert_called_once_with(
        "get_object", Params={"Bucket": s3.config.S3_BUCKET, "Key": "stem.mp3"}, ExpiresIn=90
    )
    assert factory.call_args.kwargs["endpoint_url"] == "http://public-garage:3900"


def test_storage_cli_lists_downloads_and_prints_links(monkeypatch, project_id, capsys):
    key = s3.stem_key(project_id, "vocals")
    ls = Mock(return_value=[{"Key": key, "Size": 1024 * 1024}])
    download = Mock()
    sign = Mock(return_value="signed-url")
    monkeypatch.setattr(s3, "list_objects", ls)
    monkeypatch.setattr(s3, "download", download)
    monkeypatch.setattr(dev_s3, "presign", sign)

    dev_s3.ls("stems/")
    dev_s3.get(key, "vocals.mp3")
    dev_s3.url(key)
    dev_s3.links(str(project_id))

    assert [args.args[0] for args in ls.call_args_list] == ["stems/", s3.stems_prefix(project_id)]
    download.assert_called_once_with(key, Path("vocals.mp3"))
    assert sign.call_count == 2
    output = capsys.readouterr().out
    assert "1.00 MB" in output
    assert "vocals: signed-url" in output


@pytest.mark.parametrize("args", [[], ["ls", "stems/"]])
def test_storage_cli_defaults_to_list(monkeypatch, capsys, args):
    listing = Mock(return_value=[])
    monkeypatch.setattr(s3, "list_objects", listing)
    monkeypatch.setattr(sys, "argv", ["dev_s3.py", *args])

    runpy.run_path(str(WORKER_ROOT / "dev_s3.py"), run_name="__main__")

    listing.assert_called_once_with(args[1] if args else "")
    assert "всего объектов: 0" in capsys.readouterr().out


@pytest.mark.parametrize("deleted", [True, False])
def test_run_cli_submits_and_waits_for_project(monkeypatch, capsys, deleted):
    user_id = uuid4()
    session = MagicMock()
    session.execute.return_value.scalar.return_value = None if deleted else user_id
    session.execute.return_value.all.return_value = [("vocals", "vocals.mp3")]
    factory = MagicMock()
    factory.return_value.__enter__.return_value = session
    monkeypatch.setattr(sqlalchemy.orm, "Session", factory)
    monkeypatch.setattr(dev_run.time, "sleep", Mock())
    upload = Mock()
    enqueue = Mock()
    sign = Mock(return_value="signed-url")
    monkeypatch.setattr(s3, "upload", upload)
    monkeypatch.setattr(dev_run.process_audio, "delay", enqueue)
    monkeypatch.setattr(dev_s3, "presign", sign)
    completed = None if deleted else SimpleNamespace(status="ready", duration_sec=21, error_message=None)
    monkeypatch.setattr(repo, "get_project", Mock(side_effect=[SimpleNamespace(status="processing"), completed]))
    args = ["track.mp3"] if deleted else ["track.mp3", "htdemucs_6s"]
    monkeypatch.setattr(sys, "argv", ["dev_run.py", *args])

    runpy.run_path(str(WORKER_ROOT / "dev_run.py"), run_name="__main__")

    project_insert = next(entry for entry in session.execute.call_args_list if "INSERT INTO projects" in str(entry.args[0]))
    values = project_insert.args[1]
    assert values["name"] == "track"
    assert values["model"] == ("htdemucs" if deleted else "htdemucs_6s")
    upload.assert_called_once_with(WORKER_ROOT / "test-tracks" / "track.mp3", s3.source_key(values["id"]))
    enqueue.assert_called_once_with(str(values["id"]))
    assert dev_run.time.sleep.call_count == 2
    output = capsys.readouterr().out
    if deleted:
        assert "проект удалён" in output
        assert any("INSERT INTO users" in str(entry.args[0]) for entry in session.execute.call_args_list)
        sign.assert_not_called()
    else:
        assert values["uid"] == user_id
        assert "vocals: signed-url" in output
        sign.assert_called_once_with("vocals.mp3")
