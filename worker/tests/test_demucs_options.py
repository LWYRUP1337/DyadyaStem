from subprocess import CompletedProcess
from unittest.mock import Mock

import pytest

import demucs_runner
from errors import ProcessingError


def test_rejects_unknown_model_before_starting_subprocess(monkeypatch, tmp_path):
    run = Mock()
    monkeypatch.setattr(demucs_runner.subprocess, "run", run)
    with pytest.raises(ProcessingError, match="Неизвестная модель"):
        demucs_runner.separate(tmp_path / "source.mp3", tmp_path, "unknown")
    run.assert_not_called()


def test_empty_segment_lets_demucs_use_its_default(monkeypatch, tmp_path):
    run = Mock(return_value=CompletedProcess([], 1, stderr=None))
    monkeypatch.setattr(demucs_runner.subprocess, "run", run)
    monkeypatch.setattr(demucs_runner.config, "DEMUCS_SEGMENT", "")
    with pytest.raises(ProcessingError, match="Не удалось разделить"):
        demucs_runner.separate(tmp_path / "source.mp3", tmp_path, "htdemucs")
    assert "--segment" not in run.call_args.args[0]
