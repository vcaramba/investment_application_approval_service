# Architecture and design decisions

This document describes the backend and Angular frontend. See
[frontend design](frontend.md) for client-side decisions and deployment.

## System overview

```mermaid
flowchart TD
    UI[Angular frontend] --> Proxy[Same-origin development proxy or Nginx]
    Proxy --> REST[REST API]
    Client[Local API client] --> REST
    REST --> SEC[Spring Security]
    SEC --> Ctrl[Controllers and DTO validation]
    Ctrl --> Svc[Application and approval services]
    Svc --> JPA[Spring Data JPA repositories]
    JPA --> DB[(PostgreSQL)]
    SEC --> JDBC[JDBC user details manager]
    JDBC --> DB
    Svc --> Outbox[Outbox writer using JdbcTemplate]
    Outbox --> DB
    Scheduler[Scheduled outbox relay] --> DB
    Scheduler --> Broker[RabbitMQ]
    Broker --> External[External notification consumer - out of scope]
```

The backend is a layered monolith using Java (target 21), Spring Boot, Spring
Data JPA, Spring Security, PostgreSQL, Flyway and Spring AMQP. Maven Wrapper
provides reproducible builds. Docker Compose provides infrastructure.
The developer environment uses JDK 25; Java 21 is the compilation target.

Controllers handle the REST contract and validation; services enforce business
rules and transaction boundaries; repositories handle persistence. DTOs are
returned instead of serialized JPA entities. Explicit constructors and
accessors are used rather than Lombok.

## Persistence model

```mermaid
erDiagram
    CATEGORIES ||--o{ COST_CENTERS : contains
    COST_CENTERS ||--o{ INVESTMENT_APPLICATIONS : classifies
    INVESTMENT_APPLICATIONS ||--o{ DECISIONS : records
    INVESTMENT_APPLICATIONS ||--o{ OUTBOX_EVENTS : emits
    USERS ||--o{ AUTHORITIES : has
```

- A cost center belongs to one category. The IA stores the cost center foreign
  key; its category is derived through that relationship. The API accepts both
  identifiers and validates the pair.
- Each application stores a requester username, amount, currency, required
  approval count, status and creation time.
- Decisions are append-only and unique by application and approver username.
- Accounts and authorities reside in PostgreSQL. Multiple authorities can belong
  to one account. Username values in workflow records are audit identifiers;
  user deletion, renaming and reuse are not supported by an account API.
- An outbox event stores its UUID, application ID, type, JSON payload,
  delivery status, timestamps and retry information. The unique constraint on
  application and event type prevents a second stored finalization event.

Flyway applies versioned schema migrations; Hibernate validates the schema
rather than modifying it. Reference data is initially populated by Flyway.
Demo accounts are explicitly seeded via a separate local-only SQL script.

| Version | Purpose |
| --- | --- |
| V1 | Initial relational schema, constraints and outbox table |
| V2 | Category and cost-center reference data |
| V3 | JDBC authentication tables |
| V4 | Outbox retry scheduling and index |

## Business assumptions

- Required approvals = ceil(amount / 1000), using decimal arithmetic. The
  threshold is applied to the nominal amount in each currency; no FX conversion.
- Amounts are positive, with at most ten integer digits and two fractional
  digits. Currency codes are uppercase three-letter monetary codes recognized
  by Java Currency. The same storage precision applies to every currency.
- A single rejection rejects a pending IA, regardless of earlier approvals.
  The IA becomes approved only when the required number of distinct approvers
  is reached.
- No edits/deletion of applications or decisions, no decisions on one's own
  application, and no new decisions after finalization.
- More approvals may be required than the current number of eligible approvers.
  Creation remains valid; the IA can stay pending until additional approvers
  become available or an eligible approver rejects it.
- A requester without the APPROVER role sees only their own applications.
  Anyone with APPROVER authority can see all applications. Roles can be combined;
  the self-decision restriction still applies.
- Reference categories and cost centers are illustrative and are treated as
  stable reference data; no administration endpoints are included.

## Transaction boundaries and delivery

The service obtains a pessimistic write lock on the application row before
recording a decision. A unique constraint additionally prevents duplicate
decisions. A final decision, application status change and outbox event insert
commit together in PostgreSQL. Ordinary approval requests do not contact
RabbitMQ. The relay uses a separate transaction, locks one ready outbox row with
`FOR UPDATE SKIP LOCKED`, waits for a publisher confirmation and checks for
unroutable returns before marking the event SENT.

At-least-once delivery is intentional: a crash between broker acceptance and
the application commit can cause a duplicate. Consumers must deduplicate by
the stable event ID. The local queue is durable, not a notification consumer or
a highly available deployment. See [notification design](notification-outbox.md).

## Design choices and trade-offs

| Choice | Reason and trade-off |
| --- | --- |
| Layered monolith instead of microservices | One small workflow and one database; simpler deployment and transactions. |
| PostgreSQL and Flyway | Real relational constraints, explicit versioning and row locking. The local environment needs Docker or an equivalent database. |
| Spring Data JPA plus JdbcTemplate | JPA for workflow entities; explicit JDBC SQL for JSONB outbox insertion and queue-like row claiming. Both use the same DataSource and Spring-managed transactions. |
| HTTP Basic and JDBC users | Small two-role system; avoids custom token issuance and account-management infrastructure. Requires HTTPS outside loopback-only demo use. See [security](security.md). |
| RabbitMQ instead of Kafka | Durable asynchronous notification messages, not a replayable event-stream platform. Adds a broker dependency and requires retry/idempotency handling. |
| Transactional outbox instead of direct publish | Atomic local business change and event persistence; eventual rather than immediate publication, with possible duplicate delivery. |
| Angular, standalone components and Signals | Typed forms and small services without an additional state/UI framework. The client uses relative REST URLs and does not duplicate backend approval rules. |
| Same-origin reverse proxy | Basic authentication and the session-backed CSRF token can work without relaxing CORS; deploy Nginx with the frontend container. |
| Offset pagination | Straightforward stable API and deterministic sort; very large page offsets can be inefficient. |

## Observability and limitations

Structured JSON logs and Actuator health/metrics endpoints are configured.
Relay logs identify the event, application and retry outcome without including
passwords or notification payloads. Outbox backlog can be checked in PostgreSQL.
See [notification design](notification-outbox.md) for operational details.

The backend has no FX conversion, account registration/reset, reference-data
administration, external notification consumer, exactly-once delivery, outbox
retention policy, production identity provider or broker high availability.
The frontend implements the requester and approver workflow; it does not
administer user accounts or consume notifications. Real-stack deployment
verification is a separate manual check. Do not treat the local demo
credentials as production accounts.

## Related documents

- [Frontend](frontend.md)
- [Frontend startup and tests](../frontend/README.md)
- [OpenAPI / Swagger UI](openapi.md)
- [Local development](local-development.md)
- [Application creation](ia-creation.md)
- [Approval workflow](approval-workflow.md)
- [List and detail API](query-api.md)
- [Security and access control](security.md)
- [Transactional outbox and RabbitMQ](notification-outbox.md)
- [Automated testing](testing.md)
- [Manual end-to-end testing](smoke-tests.md)
