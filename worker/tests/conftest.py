import os
from uuid import UUID

import pytest


def pytest_configure():
    os.environ.update(
        DATABASE_URL_SYNC="sqlite://",
        REDIS_URL="redis://localhost:6379/0",
        S3_ENDPOINT="http://localhost:3900",
        S3_ACCESS_KEY="test",
        S3_SECRET_KEY="test",
        S3_BUCKET="worker-tests",
    )


@pytest.fixture
def project_id():
    return UUID("9c7785fe-cfae-4d2b-bf1a-254e33defe42")
