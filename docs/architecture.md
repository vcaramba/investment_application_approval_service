# Architecture
Angular -> REST -> Spring Security -> Controllers -> Services -> JPA -> PostgreSQL.
A final status transition and outbox insert share one local database transaction. A scheduled relay publishes pending events to RabbitMQ, waits for positive publisher confirmation and checks unroutable returns before marking SENT. A crash between confirmation and marking SENT may duplicate delivery. Use stable event IDs; consumer deduplication is planned, not implemented. Start with one relay instance; multi-instance locking is future work.

## Decisions
- Java target 21; development JDK 25; Maven; layered monolith.
- PostgreSQL, Flyway, RabbitMQ, Angular, Docker Compose.
- Positive monetary amounts, BigDecimal, nominal threshold ceil(amount/1000) without currency conversion.
- Ten demo approvers planned; applications requiring more remain pending unless additional approvers become available (or a rejection occurs).
- Category derived from cost center; validate submitted category against it.
- Access rules remain to be agreed. Proposed: requester sees own, approver sees all; one decision per approver, no self-approval, no changes after final status, no edit/delete.
- Proposed concurrency: pessimistic write lock on application, unique decision constraint, one finalization event per application.
- Structured JSON logs and Actuator configured; business metrics planned.
- Proposed API: GET /api/v1/categories, GET /api/v1/categories/{id}/cost-centers, POST/GET /api/v1/applications, GET /api/v1/applications/{id}, POST /api/v1/applications/{id}/decisions, GET /api/v1/me.

## Open decisions
Currency allowlist, monetary precision (draft schema uses 2 decimals and 10 integer digits), access rules, retry policy and consumer idempotency. Reference data is illustrative.
