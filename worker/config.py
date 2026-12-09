import os


DATABASE_URL_SYNC = os.environ["DATABASE_URL_SYNC"]
REDIS_URL = os.getenv("REDIS_URL", "redis://redis:6379/0")

S3_ENDPOINT = os.environ["S3_ENDPOINT"]
S3_ACCESS_KEY = os.environ["S3_ACCESS_KEY"]
S3_SECRET_KEY = os.environ["S3_SECRET_KEY"]
S3_BUCKET = os.environ["S3_BUCKET"]
S3_REGION = os.getenv("S3_REGION", "garage")


MAX_DURATION_SEC = int(os.getenv("MAX_DURATION_SEC", "600"))
MAX_UPLOAD_MB = int(os.getenv("MAX_UPLOAD_MB", "25"))


DEMUCS_SEGMENT = os.getenv("DEMUCS_SEGMENT", "6")
DEMUCS_DEVICE = os.getenv("DEMUCS_DEVICE", "cpu")
WORK_DIR = os.getenv("WORK_DIR", "/tmp/dyadyastem")


TASK_SOFT_TIME_LIMIT_SEC = int(os.getenv("TASK_SOFT_TIME_LIMIT_SEC", "1800"))
TASK_TIME_LIMIT_SEC = TASK_SOFT_TIME_LIMIT_SEC + 120
VISIBILITY_TIMEOUT_SEC = TASK_TIME_LIMIT_SEC + 600
TASK_MAX_RETRIES = int(os.getenv("TASK_MAX_RETRIES", "5"))
TASK_RETRY_BASE_DELAY_SEC = int(os.getenv("TASK_RETRY_BASE_DELAY_SEC", "15"))
