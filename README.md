# Investment Application Approval Service
## Documentation

- [Architecture and design decisions](docs/architecture.md)
- [Local development setup](docs/local-development.md)
- [Investment application creation](docs/ia-creation.md)
- [Approval workflow](docs/approval-workflow.md)
- [Query API](docs/query-api.md)
- [Authentication and authorization](docs/security.md)
- [Transactional Outbox and RabbitMQ](docs/notification-outbox.md)
- [Automated testing](docs/testing.md)
- [Manual end-to-end testing](docs/smoke-tests.md)


## Start on Windows
Install Docker Desktop, JDK 21 or compatible JDK 25, Git and Maven. Node 24 LTS is needed later. Maven wrapper is not bundled; generate it with `mvn wrapper:wrapper -Dmaven=3.9.11` inside backend and commit the generated files. If Maven is unavailable, generate a matching project using Spring Initializr to obtain its wrapper.

```powershell
Copy-Item .env.example .env
# Edit .env and choose local passwords before starting.
docker compose up -d postgres rabbitmq
docker compose ps
```

To start the scaffold in Docker (no local Maven needed):

```powershell
docker compose --profile app up -d --build
docker compose logs -f backend
```

For local Java development, load the three password variables from your .env into the current PowerShell session (simple KEY=VALUE format):

```powershell
Get-Content .env | Where-Object { $_ -match '^[A-Z_]+=' } | ForEach-Object { $k,$v = $_ -split '=',2; [Environment]::SetEnvironmentVariable($k,$v,'Process') }
cd backend
mvn clean compile
mvn spring-boot:run
```

Health: http://localhost:8080/actuator/health .
RabbitMQ UI: http://localhost:15672 (investment / your broker password). 

## Local Development Setup

The backend runs locally using the Maven Wrapper, while PostgreSQL and RabbitMQ run in Docker containers.

### 1. Prerequisites

- JDK 21 or compatible newer version (tested with JDK 25)
- Docker Desktop with Docker Compose
- Git
- Node.js and npm (required for frontend development)

The Maven Wrapper is included in the repository, so a separate Maven installation is not required.

### 2. Configure environment variables

From the repository root, create a local environment configuration file:

```powershell
Copy-Item .env.example .env
```

Update the values in `.env` if necessary.

The `.env` file contains local credentials and is excluded from version control. Do not commit credentials or secrets to the repository.

### 3. Start infrastructure services

From the repository root, start PostgreSQL and RabbitMQ:

```powershell
docker compose up -d postgres rabbitmq
```

Verify that both containers are running and healthy:

```powershell
docker compose ps
```

| Service | Address |
|---|---|
| PostgreSQL | `localhost:5432` |
| RabbitMQ (AMQP) | `localhost:5672` |
| RabbitMQ Management UI | `http://localhost:15672` |

Infrastructure ports are bound to the local loopback interface.

RabbitMQ Management UI credentials are configured in `.env`.

### 4. Build the backend

Navigate to the backend directory:

```powershell
cd backend
```

Verify the Java and Maven versions:

```powershell
java -version
.\mvnw.cmd -version
```

Compile the application:

```powershell
.\mvnw.cmd clean compile
```

The expected result is `BUILD SUCCESS`.

### 5. Start the backend

Docker Compose automatically loads the `.env` file. When running Spring Boot locally, environment variables must be loaded separately.

From the backend directory, load the variables into the current PowerShell session:

```powershell
Get-Content ..\.env | ForEach-Object {
    if ($_ -match '^([^#=]+)=(.*)$') {
        Set-Item -Path "Env:$($matches[1])" -Value $matches[2]
    }
}
```

Start the application in the same terminal:

```powershell
.\mvnw.cmd spring-boot:run
```

During startup, Spring Boot establishes a database connection, applies pending Flyway migrations, initializes the persistence layer, and starts the embedded Tomcat server.

The backend is available at:

`http://localhost:8080`

### 6. Verify application health

Open the Spring Boot Actuator health endpoint:

`http://localhost:8080/actuator/health`

Expected response:

```json
{
  "status": "UP"
}
```

### 7. Verify database migrations (optional)

Open a separate terminal in the repository root and connect to the PostgreSQL container:

```powershell
docker compose exec postgres sh
```

Connect to the database:

```bash
psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"
```

List the database tables:

```sql
\dt
```

Verify that Flyway migrations have been applied successfully:

```sql
SELECT version, description, success
FROM flyway_schema_history
ORDER BY installed_rank;
```

All applied migrations should have `success` set to `true`.

Exit PostgreSQL and the container shell:

```bash
\q
exit
```

Database schema changes are managed through versioned Flyway migrations stored in `backend/src/main/resources/db/migration/`.

### 8. Stop the application

Stop the Spring Boot application using `Ctrl+C`.

From the repository root, stop the infrastructure containers:

```powershell
docker compose down
```

Database and RabbitMQ data are preserved in Docker named volumes.

To completely reset the local infrastructure, including persisted data, run:

```powershell
docker compose down -v
```

**Warning:** This command permanently deletes the associated Docker volumes and their data.

## Manual End-to-End Testing

The repository includes reusable PowerShell scripts for manually verifying
authentication, investment application creation, approval decisions,
notification publishing, and recovery after a RabbitMQ outage.

### Available scripts

| Script | Purpose |
| --- | --- |
| `run-local.ps1` | Starts the backend using local environment variables |
| `seed-demo-users.sql` | Populates the local database with demo accounts |
| `api-session.ps1` | Creates an authenticated API session with CSRF protection |
| `new-test-ia.ps1` | Creates a test investment application |
| `submit-test-decision.ps1` | Submits an APPROVE or REJECT decision |

All scripts are located in `backend/scripts/`.

### Prerequisites

- Docker Desktop is running.
- PostgreSQL and RabbitMQ containers are healthy.
- Backend is running locally on `http://localhost:8080`.
- Flyway migrations have been applied.
- Demo users have been created.

Run the following commands from the repository root.
Keep the backend running in a separate terminal.

### 1. Initialize authenticated API sessions

Load the reusable authentication function into the current PowerShell session:

```powershell
. .\backend\scripts\api-session.ps1
```

Create independent sessions for a requester and an approver:

```powershell
$requester = New-ApiSession "requester1" "LocalDemo-requester1!"

$approver = New-ApiSession "approver2" "LocalDemo-approver2!"
```

Each session contains HTTP Basic credentials, a CSRF token and
the associated session cookie.

The demo credentials are intended exclusively for local development
and demonstration purposes.

### 2. Verify successful notification delivery

Create an investment application with an amount of 500 EUR.
One approval is therefore required.

```powershell
$normalIA = .\backend\scripts\new-test-ia.ps1 `
    -Requester $requester `
    -Title "RabbitMQ normal flow" `
    -Amount 500

$normalIA
```

Expected application status: `PENDING`.

Verify that no notification event exists before finalization:

```powershell
docker compose exec postgres psql -U investment -d investment -c "SELECT * FROM outbox_events WHERE application_id = $($normalIA.id);"
```

Expected result: zero rows.

Submit an approval:

```powershell
$result = .\backend\scripts\submit-test-decision.ps1 `
    -Approver $approver `
    -ApplicationId $normalIA.id `
    -Decision APPROVE

$result
```

Expected application status: `APPROVED`.

Wait a few seconds and check the outbox event:

```powershell
docker compose exec postgres psql -U investment -d investment -c "SELECT id, application_id, status, retry_count, published_at FROM outbox_events WHERE application_id = $($normalIA.id);"
```

Expected result:

- Exactly one outbox event.
- Event status: `SENT`.
- Retry count: `0`.
- Publication timestamp is not null.

Verify the RabbitMQ queue:

```powershell
docker compose exec rabbitmq rabbitmqctl list_queues name messages_ready messages_unacknowledged
```

The `investment.notifications` queue should contain the published message
when no consumer has removed it.

Alternatively, open the RabbitMQ Management UI at:

http://localhost:15672

Navigate to **Queues and Streams → investment.notifications**.
Inspect the message using the requeue option if you want to retain it
in the queue.

The message's `eventId` must match the corresponding outbox event ID.

### 3. Verify recovery after a RabbitMQ outage

Stop only the RabbitMQ container:

```powershell
docker compose stop rabbitmq
```

Keep PostgreSQL and the backend running.

Create a new investment application:

```powershell
$outageIA = .\backend\scripts\new-test-ia.ps1 `
    -Requester $requester `
    -Title "RabbitMQ recovery test" `
    -Amount 500

$outageIA
```

Approve the application while RabbitMQ is unavailable:

```powershell
$result = .\backend\scripts\submit-test-decision.ps1 `
    -Approver $approver `
    -ApplicationId $outageIA.id `
    -Decision APPROVE

$result
```

Expected application status: `APPROVED`.

The approval operation must succeed independently of broker availability.

Inspect the outbox event:

```powershell
docker compose exec postgres psql -U investment -d investment -c "SELECT id, application_id, status, retry_count, published_at, next_attempt_at FROM outbox_events WHERE application_id = $($outageIA.id);"
```

After a failed delivery attempt, the expected result is:

- Event status: `PENDING`.
- Retry count: greater than zero.
- Publication timestamp is null.
- Next attempt timestamp is populated.

Restart RabbitMQ:

```powershell
docker compose up -d rabbitmq

docker compose ps
```

Wait until RabbitMQ becomes healthy.

Do not restart the backend or manually modify the outbox records.

Repeat the outbox query after the scheduled retry becomes due.

Expected result:

- The original event ID remains unchanged.
- Event status changes from `PENDING` to `SENT`.
- Retry count retains the recorded failed attempts.
- Publication timestamp is populated.
- The message is available in the RabbitMQ queue.

The recovery time depends on the exponential retry backoff.
The maximum scheduled retry delay is five minutes.

### 4. Expected verification results

| Scenario | Application status | Outbox status |
| --- | --- | --- |
| Application created | PENDING | No event |
| Final approval with RabbitMQ available | APPROVED | SENT after publication |
| Final rejection with RabbitMQ available | REJECTED | SENT after publication |
| Final approval with RabbitMQ unavailable | APPROVED | PENDING |
| RabbitMQ restored | APPROVED | SENT |

These smoke tests demonstrate that the approval workflow is independent
of broker availability and that the transactional outbox supports
reliable asynchronous notification delivery.

Delivery follows at-least-once semantics. A downstream consumer
should handle potential duplicate messages using the stable event ID.