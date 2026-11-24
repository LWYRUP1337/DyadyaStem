# DyadyaStem (ДядяStem)

DyadyaStem is a web app for practicing music with separated tracks. Upload an MP3, wait for it to finish processing, then open the project to play the stems together or jump to a spot on the waveform.

`htdemucs` separates vocals, drums, bass, and other instruments. `htdemucs_6s` adds separate guitar and piano tracks. The default upload limit is 25 MB and 10 minutes. See the [requirements](docs/requirements.md) for the rest of the practice tools planned for the app.

## Run it locally

You need Docker with Compose. From the repository root, copy `.env.example` to `.env` if you don't already have one, then start the stack.

```sh
cp .env.example .env
docker compose up --build
```

On PowerShell, use `Copy-Item .env.example .env` for the first command. The first build takes a while because the worker image downloads PyTorch and both Demucs models.

Open [the app](http://localhost:5173), register, and upload a short MP3. The project appears in your list while it processes. Click **Открыть** (Open) when it's ready. If processing fails, you can retry from the project card.

- [API health check](http://localhost:8000/health)
- [Swagger UI](http://localhost:8000/docs)
- [OpenAPI JSON](http://localhost:8000/openapi.json)

To watch an upload move through the backend and worker, run `docker compose logs -f backend worker` in another terminal. The worker has a 5 GB memory limit by default. For work that doesn't involve audio processing, use `docker compose up --build frontend backend` to start the app and its infrastructure without the worker.

## How an upload works

The Java 17 / Spring Boot backend stores the MP3 in Garage, creates a `processing` project in PostgreSQL, and queues `process_audio` in Redis. The Python / Celery worker fetches the file, runs Demucs, uploads the stems, and records the result in PostgreSQL. The React / TypeScript frontend polls the API and downloads the finished stems directly from Garage using signed URLs.

Flyway migrations in the backend own the database schema. The worker reads and writes project data using the same schema. A PostgreSQL advisory lock keeps two workers from processing the same project at once. A retry clears the project's previous stem objects before processing the source again.

## Development

### Backend

With JDK 17 installed, start the infrastructure from the repository root and run the backend with the Maven Wrapper.

```sh
docker compose up -d postgres redis garage garage-init
cd backend
./mvnw spring-boot:run
```

Use `./mvnw.cmd` on Windows. Run Maven from `backend/` so the application can read `../.env`. The local ports are `5433` for PostgreSQL, `6379` for Redis, and `3900` for Garage.

Run `./mvnw test` from `backend/`. The tests use embedded PostgreSQL. For schema changes, add a versioned migration under `backend/src/main/resources/db/migration/` and update the matching JPA entities.

### Worker

With the stack running, put a short MP3 in `worker/test-tracks/` and run the following command.

```sh
docker compose exec worker python dev_run.py track.mp3 htdemucs_6s
```

The script submits a project, waits for processing, and prints signed links to the stems. To print fresh links for an existing project, use `docker compose exec worker python dev_s3.py links PROJECT_ID`.


## Configuration

Use [`.env.example`](.env.example) as a reference for local settings. Keep `VITE_USE_MOCKS=false` when testing the full stack. If you change the frontend URL, update `FRONTEND_ORIGIN` for CORS. `S3_PUBLIC_ENDPOINT` is the Garage URL used to sign links and needs to be reachable from the browser.

## Project docs

- [Product requirements](docs/requirements.md)
- [API and worker contract](docs/api-contract.md)
- [Database schema](docs/schema.dbml)
- [Sprint plan](docs/ТЗ.md)
