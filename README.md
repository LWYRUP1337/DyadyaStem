# ДядяStem

Веб-сервис для сольной практики музыкантов. Вы загружаете трек, сервис разделяет его нейросетью на дорожки (вокал, барабаны, бас и т. д.), а дальше можно включать и отключать дорожки, зацикливать сложные места и автоматически повышать темп (Speed Ramp).

## Документация

| Документ | Что в нём |
| --- | --- |
| [docs/requirements.md](docs/requirements.md) | что должна уметь система |
| [docs/api-contract.md](docs/api-contract.md) | сущности, эндпоинты, форматы, контракт бэкенд ↔ воркер |
| [docs/schema.dbml](docs/schema.dbml) | схема БД (можно открыть на dbdiagram.io) |
| [docs/ТЗ.md](docs/ТЗ.md) | договорённости, задачи по ролям и спринтам |

## Архитектура

| Сервис | Технологии | Порт на хосте |
| --- | --- | --- |
| `frontend` | React 18, TypeScript, Vite | `5173` |
| `backend` | Java 17, Spring Boot 4, Maven, Spring Data JPA (Hibernate), Flyway | `8000` |
| `worker` | Python 3.11, Celery, Demucs, SQLAlchemy | — |
| `postgres` | PostgreSQL 16 | `5433` (внутри сети `5432`) |
| `redis` | Redis 7, брокер Celery | `6379` |
| `garage` | Garage, S3-совместимое хранилище | `3900` |
| `garage-init` | одноразовый контейнер: бакет, ключ, CORS | — |

Как это связано:

1. Бэкенд принимает mp3, кладёт его в Garage (`sources/{project_id}.mp3`), создаёт проект в статусе `processing` и ставит задачу `process_audio` в очередь Celery (Redis, очередь `celery`).
2. Воркер забирает задачу, прогоняет Demucs, кладёт стемы в `stems/{project_id}/{stem}.mp3`, пишет `tracks`, `duration_sec` и `status` прямо в Postgres.
3. Фронт опрашивает статус и, когда проект `ready`, получает от бэкенда presigned-ссылки на стемы и качает их напрямую из Garage.

Схему БД создаёт и меняет только бэкенд (миграции Flyway). Воркер схему не трогает.

## Быстрый старт

Нужны Docker и Docker Compose.

```bash
cp .env.example .env
docker compose up --build
```

После запуска:

- фронт: http://localhost:5173
- API: http://localhost:8000, здоровье: http://localhost:8000/health
- Swagger: http://localhost:8000/docs, OpenAPI JSON: http://localhost:8000/openapi.json

Воркер с Demucs тяжёлый (до 5 ГБ памяти). Если он сейчас не нужен, поднимите всё без него:

```bash
docker compose up --build frontend backend
```

## Разработка бэкенда

Бэкенд удобнее запускать локально, а инфраструктуру — в Docker. Нужен JDK 17+; Maven ставить не обязательно, в репозитории есть Maven Wrapper.

```bash
docker compose up -d postgres redis garage garage-init
```

```bash
cd backend && ./mvnw spring-boot:run
```

На Windows вместо `./mvnw` используйте `mvnw.cmd`. Бэкенд сам читает `../.env`, так что запускайте его из папки `backend`. Адреса по умолчанию смотрят на проброшенные порты: Postgres `localhost:5433`, Redis `localhost:6379`, Garage `localhost:3900`.

Тесты (поднимают встроенный Postgres, Docker не нужен):

```bash
cd backend && ./mvnw test
```

Структура:

```
backend/src/main/java/com/dyadyastem/
  config/       настройки (AppProperties), CORS, клиенты S3
  domain/       JPA-сущности и enum'ы
  repository/   Spring Data JPA репозитории
  storage/      работа с Garage: загрузка, presigned URL, удаление
  queue/        постановка задач Celery в Redis
  web/          контроллеры и обработка ошибок
backend/src/main/resources/
  application.yml
  db/migration/ миграции Flyway (V1__init.sql, V2__...)
```

Новое изменение схемы — это новый файл `V<N>__<описание>.sql`. Уже применённые миграции не редактируются. Hibernate работает в режиме `validate`: если сущность разошлась с таблицей, бэкенд не стартует.

## Разработка воркера

Положите mp3 в `worker/test-tracks/` и прогоните обработку вручную (бэкенд должен быть запущен хотя бы раз, чтобы миграции создали таблицы):

```bash
docker compose exec worker python dev_run.py track.mp3 htdemucs_6s
```

Скрипт создаёт тестового пользователя `dev@local` и проект, ставит задачу, ждёт результата и печатает ссылки на стемы. Ссылка живёт 1 час, её можно открыть прямо в браузере и послушать дорожку.

Ссылки на стемы уже обработанного проекта:

```bash
docker compose exec worker python dev_s3.py links <project_id>
```

Посмотреть содержимое бакета и скачать стем на диск:

```bash
docker compose exec worker python dev_s3.py ls stems/
```

```bash
docker compose exec worker python dev_s3.py get stems/<project_id>/vocals.mp3 /tmp/vocals.mp3
```

```bash
docker compose cp worker:/tmp/vocals.mp3 ./stems/vocals.mp3
```

В Git Bash на Windows перед командами с путями внутри контейнера добавляйте `MSYS_NO_PATHCONV=1`.

Как воркер ведёт себя при сбоях:

- веса моделей `htdemucs` и `htdemucs_6s` скачиваются при сборке образа, интернет при обработке не нужен;
- один проект одновременно обрабатывает только одна задача (advisory-блокировка Postgres), дубли пропускаются;
- временные сбои Garage, Postgres и Redis повторяются до 5 раз с растущей паузой;
- задача длиннее `TASK_SOFT_TIME_LIMIT_SEC` (по умолчанию 1800 с) останавливается, проект получает `error`;
- если контейнер убили посреди обработки, при следующем старте проект переводится в `error`, и его можно повторить;
- если проект удалили во время обработки, воркер сам уберёт загруженные стемы.

Старый том с весами больше не используется, его можно удалить: `docker volume rm dyadyastem_torch_cache`.

## Переменные окружения

Все секреты и настройки — в `.env` (в git лежит только `.env.example`).

| Переменная | Кто использует | Что это |
| --- | --- | --- |
| `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_DB` | postgres, backend, worker | доступ к БД |
| `S3_PUBLIC_ENDPOINT` | backend | адрес Garage, доступный из браузера; им подписываются presigned URL |
| `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_BUCKET` | garage-init, backend, worker | S3-ключ и бакет |
| `GARAGE_ADMIN_TOKEN`, `GARAGE_RPC_SECRET` | garage, garage-init | служебные секреты Garage |
| `JWT_SECRET`, `JWT_EXPIRE_DAYS` | backend | подпись токенов (HS256, секрет от 32 байт) |
| `MAX_UPLOAD_MB`, `MAX_DURATION_SEC` | backend, worker | лимиты файла: 25 МБ, 600 с |
| `WORKER_MEM_LIMIT`, `BACKEND_MEM_LIMIT` | worker, backend | лимиты памяти контейнеров: 5 ГБ и 768 МБ |
| `FRONTEND_ORIGIN` | backend, garage-init | origin фронта для CORS |
| `VITE_API_URL`, `VITE_USE_MOCKS` | frontend | адрес API и режим заглушек |

Внутренние адреса (`S3_ENDPOINT=http://garage:3900`, `REDIS_URL`, `DB_URL`) задаются в `docker-compose.yml`, в `.env` их писать не нужно.

## Частые проблемы

- **`garage-init` упал** — смотрите `docker compose logs garage-init`. Чаще всего `GARAGE_ADMIN_TOKEN` в `.env` поменяли после первого запуска: удалите тома `docker compose down -v` и поднимите заново.
- **Браузер не качает дорожки (CORS)** — проверьте, что `FRONTEND_ORIGIN` совпадает с адресом, с которого открыт фронт, и перезапустите `garage-init`.
- **Бэкенд не стартует с ошибкой `Schema-validation`** — сущность и миграция разошлись; добавьте миграцию.
- **Docker Desktop падает при `docker compose up --build`** — при 8 ГБ памяти одновременная сборка бэкенда (Maven) и воркера (torch) не помещается. Остановите стек (`docker compose stop`), соберите воркер отдельно (`docker compose build worker`), потом `docker compose up --build`.
- **В диспетчере задач `Vmmem` занимает 6+ ГБ** — это в основном файловый кэш Linux после сборки образов, а не память контейнеров. Реальное потребление смотрите в `docker stats`. Кэш освобождается автоматически, когда памяти не хватает; вернуть его Windows сразу можно перезапуском Docker Desktop.
- **После обновления `.env.example`** сравните свой `.env` с примером: переменные `MINIO_*` переименованы в `S3_*`, добавлены `GARAGE_RPC_SECRET` и `BACKEND_MEM_LIMIT`.
