# Investment Approval — Angular frontend

A standalone Angular application for the existing Spring Boot REST API. It supports
request creation, status-filtered lists, server-side pagination, details with
decision history, and role-aware approval/rejection. No extra backend endpoint,
database migration, or message broker configuration is required.

## Requirements

- Node.js 24 LTS (see .nvmrc); Angular 21.2 is pinned in the lockfile.
- npm and the existing backend.
- Docker Desktop for PostgreSQL, RabbitMQ and optional containerized delivery.

## Run locally (Windows PowerShell)

Start PostgreSQL and RabbitMQ and run the backend from the repository root:

```powershell
docker compose up -d postgres rabbitmq
cd backend
.\scripts\run-local.ps1
```

Ensure Flyway has completed and the local demo users have been seeded. If needed,
from the repository root (in another PowerShell terminal):

```powershell
Get-Content -Raw .\backend\scripts\seed-demo-users.sql |
    docker compose exec -T postgres psql -U investment -d investment -v ON_ERROR_STOP=1
```

See [local development](../docs/local-development.md) if you use different
database settings. Do not seed demo users in a shared or production database.

In another terminal, from the repository root:

```powershell
cd frontend
node -v
npm ci
npm start
```

Open http://localhost:4200. Angular's dev server forwards /api/** to
http://127.0.0.1:8080 via proxy.conf.json. The client uses relative API URLs,
which keep the browser's session cookie and API requests on the same origin.

## Build and test

From frontend/:

```powershell
npm test
npm run build
```

The Angular CLI uses Vitest and jsdom; no installed browser is required for these
automated tests. The production static bundle is in
dist/investment-approval-ui/browser/.

The suite checks authentication, credential scoping, CSRF acquisition,
failure handling, decision restrictions, dependent form data, pagination,
and the create/decision flows with mocked HTTP responses. The backend's real
PostgreSQL and RabbitMQ integration tests remain separate.

## Run the entire stack with Docker Compose

Stop any locally running backend and frontend first (the containers use the same
host ports). With the existing .env and from the repository root:

```powershell
docker compose -f compose.yaml -f compose.frontend.yaml --profile app up -d --build
docker compose -f compose.yaml -f compose.frontend.yaml --profile app ps
```

The extension file adds a frontend service without replacing the existing backend
or infrastructure configuration. Nginx serves the compiled Angular SPA and
forwards /api/ to the backend container.

The existing backend service must be named backend, use internal port 8080 and
have its normal database/broker configuration. If an old compose setup still
requires BOOTSTRAP_PASSWORD, remove that obsolete bootstrap environment entry
after migrating to JDBC authentication, as described in the security setup.

The application is available at http://localhost:4200 once the backend is ready.
If the demo accounts are not present, seed them after Flyway completes:

```powershell
Get-Content -Raw .\backend\scripts\seed-demo-users.sql |
    docker compose -f compose.yaml -f compose.frontend.yaml exec -T postgres psql -U investment -d investment -v ON_ERROR_STOP=1
```

Stop the stack without deleting the database volume:

```powershell
docker compose -f compose.yaml -f compose.frontend.yaml --profile app down
```

The frontend uses a Node 24 build image and Nginx stable Alpine runtime image.
Application dependencies are locked; container tags track the maintained 24/stable
lines. An immutable production deployment should pin verified image digests.

## Demo accounts

| Username | Roles | Local-only demo password |
| --- | --- | --- |
| requester1 | REQUESTER | LocalDemo-requester1! |
| requester2 | REQUESTER | LocalDemo-requester2! |
| approver1 | REQUESTER, APPROVER | LocalDemo-approver1! |
| approver2 through approver10 | APPROVER | `LocalDemo-<username>!` |

These passwords apply only to the original local demo seed and do not replace
existing passwords. They are intentionally public test credentials.

## Manual workflow

1. Sign in as requester1 and create an application for EUR 1,500.00. Select a
   category and a cost center loaded from the backend.
2. Check that the details show PENDING and two required approvals.
3. Return to the application list, select PENDING, change rows per page, and
   verify that only the requester's own applications are returned.
4. Sign out and sign in as approver2. Open the request from the list, enter an
   optional comment, select Approve and confirm.
5. The refreshed details should show one of two approvals and the decision
   history. The same approver cannot vote again.
6. Sign out and sign in as approver3. Approve the same request. It should now be
   APPROVED with two recorded approvals.
7. For rejection, create a separate PENDING request and reject it as another
   approver. A single rejection should finalize it as REJECTED.
8. Sign in as the dual-role approver1. Verify that both roles are visible, the
   create action is available, and voting on one's own application is disabled.
9. Refresh the browser. The memory-only credentials are cleared and the login
   page is displayed.

See [frontend design](../docs/frontend.md) and [security](../docs/security.md)
for security choices, trade-offs and limitations.
