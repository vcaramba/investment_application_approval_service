# Automated testing

## Run the suite

Run from the `backend` directory. Docker Desktop must be running for integration
tests. The local Spring Boot process and Compose services are not necessary for
the tests; PostgreSQL and RabbitMQ integration tests use independent
Testcontainers instances rather than the local demo database.

```powershell
.\mvnw.cmd clean test
```

For Maven's full configured verification lifecycle:

```powershell
.\mvnw.cmd clean verify
```

Check BUILD SUCCESS and zero failures/errors. Surefire reports are written under
`backend/target/surefire-reports/` (or `target/surefire-reports/` while inside backend).

## Run the frontend suite

From the repository root (Node.js 24 LTS):

```powershell
cd frontend
npm ci
npm test
npm run build
```

The Angular TestBed and Vitest suite tests authentication and CSRF interceptors,
application forms and dependent reference data, server-side pagination, and
decision authorization affordances and history refresh with mocked HTTP.
See [frontend design](frontend.md) and the [manual workflow](../frontend/README.md).

## Backend test strategy and scenarios

| Area | Test classes / behavior |
| --- | --- |
| Domain and persistence | Domain and repository tests check status, decisions and PostgreSQL mappings/constraints. |
| Creation | ApprovalCalculatorTest, CreateInvestmentApplicationRequestTest, InvestmentApplicationControllerTest, InvestmentApplicationCreationTest: amount boundaries, validation, reference matching and identity. |
| Workflow | DecisionControllerTest, ApprovalWorkflowTest: status transitions, rejection, duplicate decisions, self-decision and immutable final status. |
| Concurrency | ApprovalConcurrencyTest: independent transactions and simultaneous decisions, committed result and outbox uniqueness. |
| Query | InvestmentApplicationQueryControllerTest, InvestmentApplicationQueryTest: ownership, status filters, pagination, deterministic ordering and decision history. |
| Security | SecurityIntegrationTest: real JDBC accounts, BCrypt, HTTP Basic, different roles, disabled account, CSRF, dual-role workflow, actuator restrictions and OpenAPI/Swagger documentation access and CSRF requirements. |
| Transactional outbox | OutboxIntegrationTest: real PostgreSQL and Spring transaction proxy, finalization-only events, coordinated rollback, failed insert, retry with stable event ID, sent state and concurrent relay locking. |
| RabbitMQ | RabbitMqEventPublisherTest: real broker, publisher confirmation of persistent JSON and unroutable return. |
| Publisher failure | RabbitMqPublisherFailureTest: deterministic mocked negative confirmation, timeout and missing returns configuration. |

### Focused test runs

```powershell
.\mvnw.cmd "-Dtest=ApprovalWorkflowTest,ApprovalConcurrencyTest" test

.\mvnw.cmd "-Dtest=SecurityIntegrationTest" test

.\mvnw.cmd "-Dtest=OutboxIntegrationTest,RabbitMqEventPublisherTest,RabbitMqPublisherFailureTest" test
```

## Test boundaries

Standalone MockMvc controller tests use mocked services without the Spring
Security filter chain, isolating HTTP mapping, DTO validation, principal
forwarding and errors.

Repository/workflow slice tests use PostgreSQL via the shared repository test
base, Flyway migrations and real database constraints. Most execute inside a test
transaction. The concurrency test commits fixtures, runs separate transactions
on worker threads, verifies committed state, and explicitly cleans up. Services
constructed manually in slice tests do not independently test proxy/isolation
configuration; full-context tests exercise actual Spring beans.

Security tests create their own accounts and hashes, not the public local demo
seed. The scheduled outbox relay is disabled in unrelated full-context tests
to prevent background interference. Outbox integration tests use controlled
publisher outcomes and verify actual database commits and rollbacks. The broker
tests run on a real RabbitMQ Testcontainer, separate from the outbox DB integration
tests. No single automated cross-system E2E test is claimed; the full flow is
exercised using [manual smoke tests](smoke-tests.md).

## Troubleshooting

If a Spring test reports that the ApplicationContext failure threshold was
exceeded, inspect the first exception and its Caused by chain in the Surefire
report. Subsequent context failures may only be a consequence of that first error.
Check Docker Desktop and migration/configuration errors before changing test
assertions.
