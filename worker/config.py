import os


DATABASE_URL_SYNC = os.environ["DATABASE_URL_SYNC"]

S3_ENDPOINT = os.environ["S3_ENDPOINT"]
S3_ACCESS_KEY = os.environ["S3_ACCESS_KEY"]
S3_SECRET_KEY = os.environ["S3_SECRET_KEY"]
S3_BUCKET = os.environ["S3_BUCKET"]
S3_REGION = os.getenv("S3_REGION", "garage")


MAX_DURATION_SEC = int(os.getenv("MAX_DURATION_SEC", "600"))


DEMUCS_SEGMENT = os.getenv("DEMUCS_SEGMENT", "6")
DEMUCS_DEVICE = os.getenv("DEMUCS_DEVICE", "cpu")
DEMUCS_TIMEOUT_SEC = int(os.getenv("DEMUCS_TIMEOUT_SEC", "1800"))
WORK_DIR = os.getenv("WORK_DIR", "/tmp/dyadyastem")
