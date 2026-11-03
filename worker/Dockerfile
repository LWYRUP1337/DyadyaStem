FROM python:3.11-slim AS builder

ENV PIP_NO_CACHE_DIR=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1 \
    PIP_DEFAULT_TIMEOUT=120 \
    PIP_RETRIES=10 \
    PATH="/opt/venv/bin:$PATH" \
    TORCH_HOME=/models

RUN python -m venv /opt/venv

RUN pip install torch==2.5.1 torchaudio==2.5.1 --index-url https://download.pytorch.org/whl/cpu

COPY requirements.txt .
RUN pip install -r requirements.txt

RUN pip install --no-deps demucs==4.0.1 \
    && pip install dora-search==0.1.13 einops==0.8.2 julius==0.2.8 lameenc==1.9.0 \
       openunmix==1.3.0 pyyaml==6.0.3 tqdm==4.70.1

RUN python -c "from demucs.pretrained import get_model; get_model('htdemucs'); get_model('htdemucs_6s')"




FROM python:3.11-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PATH="/opt/venv/bin:$PATH" \
    TORCH_HOME=/models

RUN apt-get update \
    && apt-get install -y --no-install-recommends ffmpeg libsndfile1 \
    && rm -rf /var/lib/apt/lists/*

RUN useradd --create-home --uid 1000 app \
    && mkdir -p /app \
    && chown app:app /app

COPY --from=builder /opt/venv /opt/venv
COPY --from=builder --chown=app:app /models /models

WORKDIR /app
COPY --chown=app:app . .
USER app

CMD ["celery", "-A", "cel", "worker", "--loglevel=INFO", "--concurrency=1"]
