import logging
import subprocess
import sys
from pathlib import Path

import config
from errors import ProcessingError

log = logging.getLogger(__name__)


STEMS_BY_MODEL = {
    "htdemucs": ["vocals", "drums", "bass", "other"],
    "htdemucs_6s": ["vocals", "drums", "bass", "other", "guitar", "piano"],
}

OOM_RETURN_CODES = (-9, 137)


def separate(input_path: Path, out_dir: Path, model: str) -> dict[str, Path]:
    if model not in STEMS_BY_MODEL:
        raise ProcessingError("Неизвестная модель разделения")

    cmd = [
        sys.executable, "-m", "demucs.separate",
        "-n", model,
        "-d", config.DEMUCS_DEVICE,
        "--mp3", "--mp3-bitrate", "320",
        "-o", str(out_dir),
    ]
    if config.DEMUCS_SEGMENT:
        cmd += ["--segment", str(config.DEMUCS_SEGMENT)]
    cmd.append(str(input_path))

    log.info("запускаю Demucs: %s", " ".join(cmd))
    proc = subprocess.run(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE, text=True, errors="replace")

    if proc.returncode != 0:
        log.error("Demucs завершился с кодом %s:\n%s", proc.returncode, (proc.stderr or "")[-1500:])
        if proc.returncode in OOM_RETURN_CODES:
            raise ProcessingError("Не хватило памяти для обработки трека. Попробуйте трек покороче")
        raise ProcessingError("Не удалось разделить трек на дорожки")

    track_dir = out_dir / model / input_path.stem
    result: dict[str, Path] = {}
    for stem in STEMS_BY_MODEL[model]:
        path = track_dir / f"{stem}.mp3"
        if not path.is_file():
            log.error("после Demucs нет файла %s", path)
            raise ProcessingError("Не удалось разделить трек на дорожки")
        result[stem] = path
    return result
