# Investment Application Approval Service

A full-stack investment approval service. Requesters submit and track investment
applications (IAs); approvers record decisions. Applications require one approval
for every started 1,000 in the selected currency. A final status change emits a
notification event.

**Stack:** Java 21 (developed with JDK 25), Spring Boot 3.5.x, Spring Data JPA,
PostgreSQL 17, Flyway, Spring Security, RabbitMQ, Angular 21, Maven and Docker Compose.

## Documentation

| Topic | Document |
| --- | --- |
| Architecture and design decisions | [Architecture](docs/architecture.md) |
| Local development and troubleshooting | [Local development](docs/local-development.md) |
| Creating investment applications | [IA creation](docs/ia-creation.md) |
| Approval rules and concurrency | [Approval workflow](docs/approval-workflow.md) |
| Filtering, paging and decision history | [Query API](docs/query-api.md) |
| Authentication, authorization and CSRF | [Security](docs/security.md) |
| Transactional outbox and event delivery | [RabbitMQ and outbox](docs/notification-outbox.md) |
| API documentation and Swagger walkthrough | [OpenAPI / Swagger](docs/openapi.md) |
| Swagger documentation and E2E testing workflow| [Swagger](docs/swagger.md) |
| Frontend architecture and security | [Frontend design](docs/frontend.md) |
| Angular startup and UI walkthrough | [Frontend README](frontend/README.md) |
| Automated testing | [Testing](docs/testing.md) |
| Manual API and broker recovery tests | [Smoke tests](docs/smoke-tests.md) |

## 1. Quick start — full stack with Docker Compose

Only Docker Desktop or Docker Engine with Docker Compose is required to run the
complete application. No host Java, Maven or Node.js installation is needed.
Run commands from the repository root.

### Configure and start

Create a local `.env` from the supplied template if one does not already exist:

```powershell
Copy-Item .env.example .env
```

On Linux/macOS, use `cp .env.example .env`. Set local `DB_PASSWORD` and
`RABBITMQ_PASSWORD` values before starting. Never commit the real `.env`.
Do not overwrite a working environment file: changing a variable does not rotate
the password in an existing database or broker volume.

```sh
docker compose -f compose.yaml -f compose.frontend.yaml --profile app up -d --build
docker compose -f compose.yaml -f compose.frontend.yaml --profile app ps
```

Wait for PostgreSQL and RabbitMQ to be healthy, for the backend and frontend to
be running, and for [backend health](http://localhost:8080/actuator/health) to
report UP. Flyway applies the database migrations automatically.

### Seed demo users (first run)

After Flyway finishes, provision local demo accounts:

```powershell
Get-Content -Raw .\backend\scripts\seed-demo-users.sql |
    docker compose -f compose.yaml -f compose.frontend.yaml exec -T postgres psql -U investment -d investment -v ON_ERROR_STOP=1
```

Linux/macOS:

```bash
docker compose -f compose.yaml -f compose.frontend.yaml exec -T postgres psql -U investment -d investment -v ON_ERROR_STOP=1 < backend/scripts/seed-demo-users.sql
```

The separate seed is intentional: public demo credentials should not be
automatically installed in non-demo environments. Re-running it preserves
existing passwords and disabled flags.

### Access the application

| Service | Address |
| --- | --- |
| Angular UI | [localhost:4200](http://localhost:4200) |
| Swagger UI | [localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html) |
| OpenAPI JSON | [localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs) |
| Backend health | [localhost:8080/actuator/health](http://localhost:8080/actuator/health) |
| RabbitMQ Management | [localhost:15672](http://localhost:15672) |

Database (5432), AMQP (5672), backend and frontend ports are exposed on loopback.
RabbitMQ Management uses the configured broker user, investment, and broker
password, not the application demo credentials.

| Username | Roles | Local-only demo password |
| --- | --- | --- |
| requester1 | REQUESTER | `LocalDemo-requester1!` |
| requester2 | REQUESTER | `LocalDemo-requester2!` |
| approver1 | REQUESTER, APPROVER | `LocalDemo-approver1!` |
| approver2 | APPROVER | `LocalDemo-approver2!` |
| approver3 | APPROVER | `LocalDemo-approver3!` |

Accounts approver4–approver10 follow the same password pattern
`LocalDemo-<username>!`. Demo credentials are intentionally public and must
only be used on a local demonstration database.

### Quick demo workflow

1. Sign in as requester1 and create an IA for 1,500 EUR, choosing a valid category
   and cost center. Verify PENDING and two required approvals.
2. Sign in as approver2, open the IA, approve it with an optional comment and
   confirm. Verify one of two approvals and the decision history.
3. Sign in as approver3 and approve the same IA. Verify APPROVED, two distinct
   approvals and a finalization notification in RabbitMQ's
   `investment.notifications` queue after relay delivery.
4. Create another request and reject it as another user; one rejection finalizes
   the request. Check status filtering, server-side pagination and approver1's
   dual-role access (self-decisions are prohibited).

See [frontend walkthrough](frontend/README.md), [Swagger walkthrough](docs/openapi.md)
and [broker outage/recovery tests](docs/smoke-tests.md) for additional verification.

Stop the stack without deleting persistent data:

```sh
docker compose -f compose.yaml -f compose.frontend.yaml --profile app down
```

Do not use `down -v` unless deliberately resetting all local persisted data.

## 2. Build, run locally and test

For local development use JDK 21 or compatible newer JDK, Node.js 24 LTS,
npm, Docker Compose and the committed Maven Wrapper. Docker Desktop/Engine must
be running for the Testcontainers integration tests.

From the repository root, start the infrastructure and the backend:

```powershell
docker compose up -d postgres rabbitmq
cd backend
$env:SERVER_ADDRESS = "127.0.0.1"
.\scripts\run-local.ps1
```

The helper loads the root `.env` and invokes Maven Wrapper. Seed demo users if
needed after Flyway completes. In another terminal, at the repository root:

```sh
cd frontend
npm ci
npm start
```

The frontend development proxy forwards `/api/**` to localhost:8080. Do not run
local application processes at the same time as their container equivalents.
See [local development](docs/local-development.md) for additional setup and
migration verification.

### Tests and builds

Backend (from the repository root):

```powershell
cd backend
.\mvnw.cmd clean verify
```

On Linux/macOS use `./mvnw clean verify` in the backend directory.

Frontend (from the repository root):

```sh
cd frontend
npm ci
npm test
npm run build
```

Testcontainers provide real PostgreSQL and RabbitMQ instances for backend
integration tests. Angular TestBed/Vitest cover 15 frontend behaviors.
Both suites and builds passed; the four-service Compose stack was built and
manually verified. See [testing](docs/testing.md) for all test scenarios.

## 3. Architecture, design decisions and trade-offs

The layered backend keeps REST/DTO validation, business services and persistence separate.
Flyway manages the schema; Hibernate validates it.
The Angular client uses a same-origin development proxy or Nginx.
The [architecture document](docs/architecture.md) contains the system and data-model diagrams.

| Decision | Rationale and trade-off |
| --- | --- |
| Layered monolith | One small workflow and database do not justify microservices or distributed business transactions. |
| PostgreSQL / Flyway | Strong relational constraints, explicit schema management and real locking semantics; requires a database container. |
| JPA + JdbcTemplate | JPA for domain entities; explicit SQL for JSONB outbox insertion and event claiming. |
| HTTP Basic + JDBC authentication | Simple Spring Security mechanism instead of custom JWT/SSO. Rejected hardcoded Java in-memory demo users in favor of database-backed accounts, BCrypt and a separate local SQL seed. |
| CSRF and same-origin proxy | Preserves browser write protection without permissive CORS or disabled CSRF. Authentication is checked per request; the CSRF token is session-backed. Angular keeps credentials in memory only. |
| Pessimistic row locking | Serializes decisions on one IA; a unique decision constraint prevents duplicates. Contention is the trade-off. |
| RabbitMQ + transactional outbox | A durable notification queue rather than Kafka's event-streaming model. Atomic local state/event persistence and asynchronous delivery, with retries and possible duplicates. |
| Angular standalone components | Small services, Reactive Forms and plain CSS avoid unnecessary NgRx/UI framework complexity. |
| Explicit Java accessors | Avoided Lombok this time to keep code and generated behavior easy to inspect. |
| Offset pagination | Straightforward and deterministic, but large offsets and changing datasets can affect efficiency and page stability. |

**Event guarantees:** the final status, decision and outbox insert commit atomically in PostgreSQL.
The relay publishes to RabbitMQ with confirmations, mandatory routing and capped retry backoff.
Delivery is at least once under recovery; consumers deduplicate by stable event ID.
SENT is not proof of downstream consumption. See [notification design](docs/notification-outbox.md).

## 4. Security and business assumptions

| Action | REQUESTER only | APPROVER only | Both roles |
| --- | --- | --- | --- |
| Create IA | Yes | No | Yes |
| List/read IAs | Own only | All | All |
| Decide on another user's pending IA | No | Yes | Yes |
| Decide on own IA | No | No | No |
| Actuator metrics | No | Yes | Yes |

All business API endpoints require authentication. POST endpoints also require
CSRF protection. Health and Swagger documentation GET routes are public for
local review; other unspecified routes are denied. Inaccessible applications
return 404 to requester-only users. See [security](docs/security.md).

- Required approvals = ceil(amount / 1000), using BigDecimal. No FX conversion:
  the threshold is applied to the nominal amount in each valid monetary currency.
  Amounts must be positive with up to ten integer and two fractional digits.
- The cost center must belong to the selected category. Illustrative reference
  data comes from Flyway; administrative reference-data maintenance is out of scope.
- A single rejection rejects the IA; distinct approvals reaching its threshold
  approve it. Final states are immutable, and each user may decide at most once.
- Users may have both roles, but cannot approve or reject their own IA.
  Identity comes from authentication, not the request body.
- Creation is allowed even if more approvals are required than current eligible
  approvers. The IA can remain pending until new approvers join or a rejection
  takes place.
- No edit/delete API exists for IAs or decisions. Decision history is retained.
- Notification means publishing an event for another system, not delivering
  email. Account provisioning outside the demo is an administrator's responsibility.

## 5. Observability

- Spring Boot Actuator health: `GET /actuator/health`.
- Micrometer metrics: `GET /actuator/metrics` (APPROVER only), including HTTP
  request timing, JVM memory and connection-pool metrics.
- Structured JSON logs and outbox event/application IDs, retry counts
  and retry delays for delivery diagnostics.

Inspect backend logs:

```sh
docker compose -f compose.yaml -f compose.frontend.yaml logs --tail 50 backend
```

The PostgreSQL outbox status and retry information provide a durable record
of delivery progress. See [notification design](docs/notification-outbox.md).
A separate monitoring dashboard or alerting stack is outside the assignment.

## 6. Known limitations and future improvements

- **Production security:** HTTPS, SSO or managed identity, credential rotation,
  audited user/role administration, rate limiting, and restricted Swagger access.
  Public demo passwords and local HTTP are not for production.
- **Reliable messaging at scale:** an idempotent downstream consumer, outbox
  retention, backlog/age alerts, dead-letter policy and resilient broker.
  The relay currently holds a database connection and outbox row lock while
  waiting for confirmation; a lease-based approach could improve throughput.
- **Additional workflow:** FX conversion, configurable thresholds,
  cancellation/amendment and reference-data management are deliberately omitted.
- **Frontend:** sign-in is required after refresh; application status updates
  require refreshing or reloading the relevant data. No WebSocket/SSE or in-app
  notification inbox is implemented.
- **Delivery and quality:** add real-service browser tests in CI, dependency and
  docker image scanning, immutable deployment image digests, and production secrets
  management. Frontend tests use mocked HTTP; real-stack smoke testing is manual.

## 7. AI usage note

I used ChatGPT to help plan the architecture, generate initial implementations and behavioral tests,
and draft the documentation.
I made the architectural decisions, integrated the increments
into my repository, ran the tests and manually verified the approval workflow,
Swagger, Angular UI and Docker Compose deployment.

I rejected the initial suggestion to hardcode requesters and approvers in a
Java Spring Security configuration bean (the in-memory UserDetailsService).
Instead, I selected JDBC authentication with PostgreSQL, Flyway-managed security
tables and a separate SQL seed for demonstration accounts.
I also extended the role model to allow users to hold both roles while preventing self-approval,
chose explicit Java accessors over Lombok, and retained CSRF protection for the browser client.
