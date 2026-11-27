from importlib import import_module
from subprocess import CompletedProcess

import pytest

from errors import ProcessingError


@pytest.fixture
def runner(monkeypatch):
    monkeypatch.setenv("DATABASE_URL_SYNC", "postgresql://localhost/test")
    monkeypatch.setenv("S3_ENDPOINT", "http://localhost:3900")
    monkeypatch.setenv("S3_ACCESS_KEY", "test")
    monkeypatch.setenv("S3_SECRET_KEY", "test")
    monkeypatch.setenv("S3_BUCKET", "test")
    return import_module("demucs_runner")


@pytest.mark.parametrize(
    ("model", "stems"),
    [
        ("htdemucs", {"vocals", "drums", "bass", "other"}),
        ("htdemucs_6s", {"vocals", "drums", "bass", "other", "guitar", "piano"}),
    ],
)
def test_collects_expected_stems(runner, monkeypatch, tmp_path, model, stems):
    source = tmp_path / "source.mp3"
    output = tmp_path / "output"
    tracks = output / model / source.stem

    def run_demucs(command, **_):
        assert command[command.index("-n") + 1] == model
        assert command[-1] == str(source)
        tracks.mkdir(parents=True)
        for stem in stems:
            (tracks / f"{stem}.mp3").touch()
        return CompletedProcess(command, 0)

    monkeypatch.setattr(runner.subprocess, "run", run_demucs)

    assert runner.separate(source, output, model) == {
        stem: tracks / f"{stem}.mp3" for stem in stems
    }


@pytest.mark.parametrize(
    ("return_code", "message"),
    [(0, "Не удалось разделить"), (1, "Не удалось разделить"), (137, "Не хватило памяти")],
)
def test_reports_missing_stems_or_process_failure(
    runner, monkeypatch, tmp_path, return_code, message
):
    def run_demucs(command, **_):
        return CompletedProcess(command, return_code, stderr="")

    monkeypatch.setattr(runner.subprocess, "run", run_demucs)

    with pytest.raises(ProcessingError, match=message):
        runner.separate(tmp_path / "source.mp3", tmp_path / "output", "htdemucs")
