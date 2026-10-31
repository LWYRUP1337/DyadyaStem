import sys
import time
import uuid
from pathlib import Path

from sqlalchemy import text
from sqlalchemy.orm import Session

import repo
import s3
from db import engine
from dev_s3 import presign
from tasks.process_audio import process_audio


def main() -> None:
    path = Path(__file__).resolve().parent / "test-tracks" / sys.argv[1]
    model = sys.argv[2] if len(sys.argv) > 2 else "htdemucs"
    project_id = uuid.uuid4()
    key = s3.source_key(project_id)

    s3.upload(path, key)
    with Session(engine) as session, session.begin():
        user_id = session.execute(text("SELECT id FROM users WHERE email = 'dev@local'")).scalar()
        if user_id is None:
            user_id = uuid.uuid4()
            session.execute(
                text("INSERT INTO users (id, email, password_hash) VALUES (:id, 'dev@local', 'x')"),
                {"id": user_id},
            )
        session.execute(
            text(
                "INSERT INTO projects (id, user_id, name, status, model, source_file_key) "
                "VALUES (:id, :uid, :name, 'processing', :model, :key)"
            ),
            {"id": project_id, "uid": user_id, "name": path.stem[:100], "model": model, "key": key},
        )
        session.execute(text("INSERT INTO project_states (project_id) VALUES (:id)"), {"id": project_id})

    process_audio.delay(str(project_id))
    print(f"проект {project_id} создан, задача поставлена. Логи: docker compose logs -f worker")

    project = wait_until_processed(project_id)
    if project is None:
        print("проект удалён во время обработки")
        return
    print("duration_sec:", project.duration_sec, "| error_message:", project.error_message)
    with Session(engine) as session:
        rows = session.execute(
            text("SELECT stem_type, file_key FROM tracks WHERE project_id = :id ORDER BY stem_type"),
            {"id": project_id},
        ).all()
    for stem, file_key in rows:
        print(f"  {stem}: {presign(file_key)}")


def wait_until_processed(project_id: uuid.UUID) -> repo.Project | None:
    while True:
        time.sleep(3)
        project = repo.get_project(project_id)
        if project is None:
            return None
        print("статус:", project.status)
        if project.status != repo.PROCESSING:
            return project


if __name__ == "__main__":
    main()
