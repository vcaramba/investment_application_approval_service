# Local development (Windows PowerShell)

## Prerequisites

- JDK 21 or compatible newer JDK (development tested with JDK 25).
- Git and Docker Desktop with Docker Compose.
- Maven Wrapper committed in `backend/`; a separately installed Maven is
  not required for normal builds.
- Node.js and npm for the planned Angular frontend; frontend instructions
  will be added after implementation.

All commands start from the repository root unless stated otherwise.

## Configure and launch infrastructure

Create the local environment file only if it does not already exist:

```powershell
if (-not (Test-Path .env)) {
    Copy-Item .env.example .env
}
```

Set private `DB_PASSWORD` and `RABBITMQ_PASSWORD` values before creating the
containers. The obsolete bootstrap authentication variables are no longer
required. Do not commit the local `.env` file. Changing a password in `.env`
does not automatically update accounts in an already initialized named volume.

```powershell
docker compose up -d postgres rabbitmq
docker compose ps
```

Wait until both containers are healthy.

| Service | Address |
| --- | --- |
| PostgreSQL | localhost:5432 |
| RabbitMQ AMQP | localhost:5672 |
| RabbitMQ Management UI | http://localhost:15672 |
| Backend (local development) | http://localhost:8080 |

The Compose infrastructure ports are bound to loopback. Management UI credentials
are the configured RabbitMQ username (starter default `investment`) and broker
password, not the application demo user credentials.

## Compile and start backend

```powershell
Set-Location backend
java -version
.\mvnw.cmd -version
.\mvnw.cmd clean compile
Set-Location ..
```

Start the existing helper script from the root. Bind the locally launched
server to loopback for the demo accounts (use this setting only for the local
process, not the backend container):

```powershell
$env:SERVER_ADDRESS = "127.0.0.1"
.\backend\scripts\run-local.ps1
```

The script uses its own path to locate the backend directory, Maven Wrapper and
repository-root `.env`. It loads environment variables for the child Maven
process and starts Spring Boot. If Windows blocks the script, in that PowerShell
session first run:

```powershell
Set-ExecutionPolicy -ExecutionPolicy RemoteSigned -Scope Process
```

Keep the backend running. Open a second terminal at the repository root and check
the public health endpoint:

```powershell
curl.exe -i http://localhost:8080/actuator/health
```

When dependencies are healthy, expect HTTP 200 and status UP (the response can
contain health-group metadata).

## Check Flyway and seed demo accounts

Spring Boot applies pending Flyway migrations at startup. Verify:

```powershell
docker compose exec postgres psql -U investment -d investment -c "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
```

Versions 1–4 should be present and successful for the current backend.
Do not manually edit already applied migrations or create missing columns
outside Flyway. If a migration is missing, verify the SQL file is under
`backend/src/main/resources/db/migration/`, stop the backend, build cleanly
and restart.

After migration, explicitly seed local demonstration accounts:

```powershell
Get-Content -Raw .\backend\scripts\seed-demo-users.sql | docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U investment -d investment
```

The seed is local-only, not an automatic migration. See [security](security.md)
for credentials, roles and idempotency behavior.

Verify the API identity:

```powershell
curl.exe -i -u requester1 http://localhost:8080/api/v1/me
```

Enter the documented local demo password when prompted. Expect HTTP 200 and the
REQUESTER role. A request without authentication should return 401.

## Optional containerized backend

The starter Compose configuration includes a backend service under the `app`
profile. With the local backend stopped and the updated Compose environment
(no obsolete BOOTSTRAP_PASSWORD mapping), it can be built and started using:

```powershell
docker compose --profile app up -d --build
docker compose logs -f backend
```

Wait for startup/migrations and execute the same local-only seed step if needed.
This option currently covers the backend and infrastructure; full frontend
container deployment and final delivery verification remain separate work.
Do not run both local and containerized backends on port 8080.

## Tests and smoke tests

- [Automated tests and build commands](testing.md)
- [Manual end-to-end scenarios](smoke-tests.md)

## Stop and reset

Stop a locally running backend with Ctrl+C. From the repository root:

```powershell
docker compose down
```

Named volumes preserve local database and broker data. Only when you
intentionally want a **destructive reset of the local demonstration state**, run:

```powershell
docker compose down -v
```

This deletes the Compose project's named volumes and their data. After a reset,
restart infrastructure/backend, let Flyway create the schema, and seed demo users
again.
