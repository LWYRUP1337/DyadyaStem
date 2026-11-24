from unittest.mock import Mock, call

import pytest

import s3


@pytest.fixture
def storage(monkeypatch):
    factory = Mock()
    monkeypatch.setattr(s3.boto3, "client", factory)
    s3._client.cache_clear()
    yield factory.return_value, factory
    s3._client.cache_clear()


def test_storage_paths_match_worker_contract(project_id):
    assert s3.source_key(project_id) == f"sources/{project_id}.mp3"
    assert s3.stems_prefix(project_id) == f"stems/{project_id}/"
    assert s3.stem_key(project_id, "vocals") == f"stems/{project_id}/vocals.mp3"


def test_transfer_uses_garage_bucket_and_content_type(storage, tmp_path):
    client, factory = storage
    filename = tmp_path / "track.mp3"
    s3.download("source", filename)
    s3.upload(filename, "stem")
    client.download_file.assert_called_once_with(s3.config.S3_BUCKET, "source", str(filename))
    client.upload_file.assert_called_once_with(
        str(filename), s3.config.S3_BUCKET, "stem", ExtraArgs={"ContentType": "audio/mpeg"}
    )
    factory.assert_called_once()
    args, options = factory.call_args
    assert args == ("s3",)
    assert options["endpoint_url"] == s3.config.S3_ENDPOINT
    assert options["config"].signature_version == "s3v4"
    assert options["config"].s3 == {"addressing_style": "path"}


def test_clean_prefix_deletes_objects_from_all_pages(storage):
    client, _ = storage
    paginator = client.get_paginator.return_value
    paginator.paginate.return_value = [
        {"Contents": [{"Key": "stems/test/old.mp3"}]},
        {},
        {"Contents": [{"Key": "stems/test/partial.mp3"}]},
    ]
    s3.delete_prefix("stems/test/")
    client.get_paginator.assert_called_once_with("list_objects_v2")
    paginator.paginate.assert_called_once_with(Bucket=s3.config.S3_BUCKET, Prefix="stems/test/")
    assert client.delete_object.call_args_list == [
        call(Bucket=s3.config.S3_BUCKET, Key="stems/test/old.mp3"),
        call(Bucket=s3.config.S3_BUCKET, Key="stems/test/partial.mp3"),
    ]
