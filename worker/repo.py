import uuid
from dataclasses import dataclass
from datetime import datetime

from sqlalchemy import delete, func, insert, select, update
from sqlalchemy.orm import Session

from db import engine
from models import projects, tracks

PROCESSING = "processing"


@dataclass(frozen=True)
class Project:
    id: uuid.UUID
    status: str
    model: str
    duration_sec: int | None
    source_url: str | None
    source_file_key: str | None
    error_message: str | None
    updated_at: datetime | None


def get_project(project_id: uuid.UUID) -> Project | None:
    with Session(engine) as session:
        row = session.execute(select(projects).where(projects.c.id == project_id)).mappings().first()
        return Project(**row) if row else None


def set_source_file_key(project_id: uuid.UUID, key: str) -> bool:
    with Session(engine) as session, session.begin():
        result = session.execute(
            update(projects)
            .where(projects.c.id == project_id, projects.c.status == PROCESSING)
            .values(source_file_key=key, updated_at=func.now())
        )
        return result.rowcount > 0


def mark_ready(project_id: uuid.UUID, duration_sec: int, stem_keys: dict[str, str]) -> bool:
    with Session(engine) as session, session.begin():
        result = session.execute(
            update(projects)
            .where(projects.c.id == project_id, projects.c.status == PROCESSING)
            .values(status="ready", duration_sec=duration_sec, error_message=None, updated_at=func.now())
        )
        if result.rowcount == 0:
            return False
        session.execute(delete(tracks).where(tracks.c.project_id == project_id))
        session.execute(
            insert(tracks),
            [
                {"id": uuid.uuid4(), "project_id": project_id, "stem_type": stem, "file_key": key}
                for stem, key in stem_keys.items()
            ],
        )
        return True


def mark_error(project_id: uuid.UUID, message: str) -> bool:
    with Session(engine) as session, session.begin():
        result = session.execute(
            update(projects)
            .where(projects.c.id == project_id, projects.c.status == PROCESSING)
            .values(status="error", error_message=message[:1000], updated_at=func.now())
        )
        if result.rowcount == 0:
            return False
        session.execute(delete(tracks).where(tracks.c.project_id == project_id))
        return True
