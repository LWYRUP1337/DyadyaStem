from uuid import uuid4

import pytest
from sqlalchemy import create_engine, insert, select, update
from sqlalchemy.exc import IntegrityError

import repo
from models import metadata, projects, tracks


@pytest.fixture
def database(monkeypatch, project_id):
    engine = create_engine("sqlite://")
    metadata.create_all(engine)
    monkeypatch.setattr(repo, "engine", engine)
    with engine.begin() as connection:
        connection.execute(
            insert(projects),
            {"id": project_id, "status": "processing", "model": "htdemucs", "error_message": "old error"},
        )
        connection.execute(
            insert(tracks),
            {"id": uuid4(), "project_id": project_id, "stem_type": "stale", "file_key": "old"},
        )
    yield engine
    engine.dispose()


def read_tracks(database, project_id):
    with database.connect() as connection:
        rows = connection.execute(
            select(tracks.c.stem_type, tracks.c.file_key).where(tracks.c.project_id == project_id)
        )
        return {stem: key for stem, key in rows}


def test_get_project_missing_and_present(database, project_id):
    assert repo.get_project(uuid4()) is None
    assert repo.get_project(project_id).model == "htdemucs"


def test_ready_replaces_tracks_and_duplicate_cannot_change_them(database, project_id):
    stems = {"bass": "new-bass", "vocals": "new-vocals"}
    assert repo.mark_ready(project_id, 20, stems)
    project = repo.get_project(project_id)
    assert (project.status, project.duration_sec, project.error_message) == ("ready", 20, None)
    assert project.updated_at is not None
    assert not repo.mark_ready(project_id, 99, {"piano": "unexpected"})
    assert not repo.mark_error(project_id, "late failure")
    assert read_tracks(database, project_id) == stems
    assert repo.get_project(project_id) == project


def test_ready_rolls_back_project_and_track_changes_on_insert_failure(database, project_id):
    with database.begin() as connection:
        connection.exec_driver_sql(
            "CREATE TRIGGER reject_bass BEFORE INSERT ON tracks WHEN NEW.stem_type = 'bass' "
            "BEGIN SELECT RAISE(ABORT, 'test failure'); END"
        )

    with pytest.raises(IntegrityError):
        repo.mark_ready(project_id, 20, {"bass": "new-bass"})

    assert repo.get_project(project_id).status == "processing"
    assert read_tracks(database, project_id) == {"stale": "old"}


def test_error_truncates_message_and_removes_tracks(database, project_id):
    assert repo.mark_error(project_id, "x" * 1200)
    project = repo.get_project(project_id)
    assert (project.status, project.error_message) == ("error", "x" * 1000)
    assert project.updated_at is not None
    assert read_tracks(database, project_id) == {}

    with database.begin() as connection:
        connection.execute(update(projects).where(projects.c.id == project_id).values(status="processing"))
    assert repo.mark_ready(project_id, 20, {"vocals": "clean"})
    assert read_tracks(database, project_id) == {"vocals": "clean"}
