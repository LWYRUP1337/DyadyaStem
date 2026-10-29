from celery import Celery

import config

app = Celery(
    "dyadyastem_worker",
    broker=config.REDIS_URL,
    include=["tasks.process_audio"],
)

app.conf.update(
    task_acks_late=True,
    worker_prefetch_multiplier=1,
    broker_connection_retry_on_startup=True,
    broker_transport_options={"visibility_timeout": config.VISIBILITY_TIMEOUT_SEC},
    task_soft_time_limit=config.TASK_SOFT_TIME_LIMIT_SEC,
    task_time_limit=config.TASK_TIME_LIMIT_SEC,
    timezone="UTC",
)
