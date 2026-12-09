import logging
import shutil
import uuid
from pathlib import Path

import botocore.exceptions
import redis.exceptions
import sqlalchemy.exc
from celery.exceptions import SoftTimeLimitExceeded
from celery.signals import worker_ready
from celery.utils.log import get_task_logger
from mutagen import MutagenError
from mutagen.mp3 import MP3

import claims
import config
import repo
import s3
from cel import app
from demucs_runner import separate
from errors import ProcessingError
from source_download import download_source

log = get_task_logger(__name__)
recovery_log = logging.getLogger("dyadyastem.recovery")

TRANSIENT_ERRORS = (
    botocore.exceptions.ConnectionError,
    botocore.exceptions.HTTPClientError,
    sqlalchemy.exc.OperationalError,
    redis.exceptions.ConnectionError,
)


@app.task(bind=True, name="process_audio", max_retries=config.TASK_MAX_RETRIES)
def process_audio(self, project_id: str) -> None:
    try:
        pid = uuid.UUID(project_id)
    except ValueError:
        log.error("некорректный project_id=%r", project_id)
        return

    try:
        recover_interrupted()
        with claims.claim(pid) as claimed:
            if not claimed:
                log.warning("проект %s уже обрабатывается, пропускаю дубль", pid)
                return
            _process(pid)
    except TRANSIENT_ERRORS as e:
        if self.request.retries < self.max_retries:
            delay = config.TASK_RETRY_BASE_DELAY_SEC * 2 ** self.request.retries
            log.warning("проект %s: временная ошибка (%s), повтор через %s с", pid, e, delay)
            raise self.retry(exc=e, countdown=delay)
        log.error("проект %s: временная ошибка не прошла за %s попыток", pid, self.max_retries)
        _fail(pid, "Сервис временно недоступен, попробуйте ещё раз")


@worker_ready.connect
def _recover_on_start(**_) -> None:
    recover_interrupted()


def recover_interrupted() -> None:
    for pid in claims.interrupted():
        with claims.claim(pid) as claimed:
            if claimed and repo.mark_error(pid, "Обработка прервалась, попробуйте ещё раз"):
                recovery_log.warning("проект %s: обработка была прервана, статус переведён в error", pid)
                s3.delete_prefix(s3.stems_prefix(pid))


def _process(pid: uuid.UUID) -> None:
    project = repo.get_project(pid)
    if project is None or project.status != repo.PROCESSING:
        log.warning("проект %s не найден или уже не в обработке, пропускаю", pid)
        return

    log.info("старт, проект %s, модель %s", pid, project.model)
    work_dir = Path(config.WORK_DIR) / str(pid)
    try:
        s3.delete_prefix(s3.stems_prefix(pid))
        input_path = _fetch_source(project, work_dir)
        duration_sec = _check_mp3(input_path)
        if project.source_url:
            key = s3.source_key(pid)
            s3.upload(input_path, key)
            if not repo.set_source_file_key(pid, key):
                s3.delete(key)
                return
        stems = separate(input_path, work_dir / "out", project.model)
        stem_keys = _upload_stems(pid, stems)
        if repo.mark_ready(pid, duration_sec, stem_keys):
            log.info("готово, проект %s (%s дорожек, %s с)", pid, len(stem_keys), duration_sec)
        else:
            log.warning("проект %s удалён или изменён во время обработки, убираю стемы", pid)
            s3.delete_prefix(s3.stems_prefix(pid))
    except TRANSIENT_ERRORS:
        raise
    except SoftTimeLimitExceeded:
        log.error("проект %s: превышен лимит времени", pid)
        _fail(pid, "Обработка заняла слишком много времени и была остановлена")
    except ProcessingError as e:
        log.error("проект %s: %s", pid, e)
        _fail(pid, str(e))
    except Exception:
        log.exception("непредвиденная ошибка, проект %s", pid)
        _fail(pid, "Внутренняя ошибка при обработке трека")
    finally:
        shutil.rmtree(work_dir, ignore_errors=True)


def _fetch_source(project: repo.Project, work_dir: Path) -> Path:
    work_dir.mkdir(parents=True, exist_ok=True)
    dest = work_dir / "input.mp3"
    if project.source_url:
        download_source(project.source_url, dest, config.MAX_UPLOAD_MB)
        return dest
    if project.source_file_key:
        s3.download(project.source_file_key, dest)
        return dest
    raise ProcessingError("У проекта нет исходного файла")


def _check_mp3(path: Path) -> int:
    try:
        length = MP3(str(path)).info.length
    except MutagenError:
        raise ProcessingError("Файл не распознан как mp3 или повреждён")
    if length > config.MAX_DURATION_SEC:
        raise ProcessingError(f"Трек длиннее {config.MAX_DURATION_SEC // 60} минут")
    return max(1, round(length))


def _upload_stems(pid: uuid.UUID, stems: dict[str, Path]) -> dict[str, str]:
    keys = {}
    for stem, path in stems.items():
        key = s3.stem_key(pid, stem)
        s3.upload(path, key)
        keys[stem] = key
    return keys


def _fail(pid: uuid.UUID, message: str) -> None:
    try:
        s3.delete_prefix(s3.stems_prefix(pid))
    except Exception:
        log.warning("не удалось очистить стемы проекта %s", pid, exc_info=True)
    try:
        repo.mark_error(pid, message)
    except Exception:
        log.exception("не удалось записать ошибку в БД, проект %s", pid)
