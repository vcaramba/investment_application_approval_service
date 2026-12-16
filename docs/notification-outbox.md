# Finalization notification: Transactional Outbox + RabbitMQ

The backend emits one versioned finalization event whenever an application
changes from PENDING to APPROVED or REJECTED. RabbitMQ is used as the durable
message broker for a potential external notification system. The application
does not send email or implement the external consumer.

## Configuration

The original AMQP starter and Docker Compose broker are reused. The relevant
settings in `backend/src/main/resources/application.yml` are:

```yaml
spring:
  rabbitmq:
    host: ${RABBITMQ_HOST:localhost}
    port: 5672
    username: ${RABBITMQ_USER:investment}
    password: ${RABBITMQ_PASSWORD}
    connection-timeout: 5s
    publisher-confirm-type: correlated
    publisher-returns: true
    template:
      mandatory: true
app:
  outbox:
    enabled: true
    poll-interval-ms: 2000
    confirm-timeout-ms: 5000
```

Merge these settings into the existing configuration; do not duplicate the
`spring` root. The outbox settings shown are defaults and are optional to specify.
The connection timeout is recommended to bound connection setup waits.
Disabling the scheduler does not disable atomic outbox writes. The publisher
requires correlated confirms and returns, and enables mandatory publishing.
Without the required configuration, publication fails safely and stays pending.

Flyway V4 adds next_attempt_at and an index for eligible PENDING rows to the
outbox table originally created in V1.

## Design

```mermaid
flowchart TD
    A[Decision request] --> B[ApprovalService - lock IA]
    B --> C{Final status reached?}
    C -->|No| D[Commit decision only]
    C -->|Yes| E[Update status + insert outbox event]
    E --> F[One PostgreSQL commit]
    F --> G[Scheduled relay selects due PENDING event]
    G --> H[Publish persistent JSON to RabbitMQ]
    H --> I{Confirmed and routable?}
    I -->|Yes| J[Mark SENT and commit]
    I -->|No or uncertain| K[Keep PENDING and schedule retry]
    K --> G
    J --> L[External notification consumer can react]
```

The consumer can actually receive the message as soon as the broker has routed it;
it need not wait for the application's SENT update. SENT is local bookkeeping,
not a notification delivery receipt.

### Atomicity

- `ApprovalService.recordDecision` is transactional and locks the IA, as before.
- If the IA leaves PENDING, `OutboxWriter.recordFinalization` serializes and
  inserts one event using the same database transaction. Propagation.MANDATORY
  prevents accidental use outside a service transaction.
- JPA persists the decision and status; JdbcTemplate writes the JSONB outbox row
  using the same DataSource and Spring-managed transaction. The database unique
  constraint on (application_id, event_type) is an extra safeguard.
- A business or serialization/database failure rolls back the status, decision
  and event together. RabbitMQ is never contacted from the decision request.
- No event is created for a partial approval or for rejected decision attempts.
  Previously finalized applications are not retroactively backfilled.

JdbcTemplate is used specifically for the PostgreSQL JSONB insert and native
`SELECT ... FOR UPDATE SKIP LOCKED` relay query. Business persistence stays on
Spring Data JPA; no extra ORM mapping or library is needed for the outbox.

### Delivery and retry

- One scheduled poll runs every 2 seconds after the previous run completes.
  It attempts up to 20 events, stopping early on an empty result or failed publish.
- Each attempt selects one eligible PENDING row with FOR UPDATE SKIP LOCKED
  in its own transaction. A second relay can skip a row already locked by another
  worker. No IA row is locked during publishing.
- Publish a persistent JSON message to the durable direct exchange
  `investment.events`, routing key `ia.finalized`, bound to the durable queue
  `investment.notifications`.
- Wait for a correlated publisher confirmation; also check returned messages.
  A positive confirm alone does not establish routing. Unroutable messages
  (mandatory return), negative confirms, connection failures and confirmation
  timeouts keep the row PENDING.
- On failure increment retry_count and set next_attempt_at. Backoff: 5, 10, 20,
  40, 80, 160, then 300 seconds maximum. No terminal drop/dead-letter cutoff is
  implemented; pending events are retained until a successful publication.
- On a positive confirmation with no return set SENT and published_at.
  SENT rows are not selected again.
- Event ID and message ID remain stable. Correlation ID is unique for each attempt.

**Delivery semantics:** at-least-once delivery under recovery, not exactly-once.
A process may crash after RabbitMQ accepted a message but before the SENT update
committed; timeout may also leave delivery uncertain. The relay can then deliver a
duplicate. A consumer should persist processed eventIds (idempotency). No external
notification consumer or real e-mail service is implemented in this assignment.
A positive confirm confirms broker acceptance, not consumption by a downstream
system.

**Trade-off:** the relay holds one database row lock and connection while waiting
for broker confirmation. The wait for the confirmation itself is bounded by the
configured timeout; network connection/channel setup can add time. This is a
simple design appropriate for the small demo. At high throughput, consider a
claim/lease scheme, separate retry policies, monitoring, row retention, quorum
queues and a dedicated notification consumer. The local broker is single-node,
not a high-availability deployment. There is no ordering guarantee across
different applications.

### Event contract (example)

```json
{
  "eventId": "72998fba-3fd4-4a63-9929-133f4d5381df",
  "eventType": "INVESTMENT_APPLICATION_FINALIZED",
  "schemaVersion": 1,
  "applicationId": 42,
  "status": "APPROVED",
  "requester": "requester1",
  "requiredApprovals": 2,
  "receivedApprovals": 2,
  "occurredAt": "2026-12-16T12:00:00Z"
}
```

The same type is emitted for either APPROVED or REJECTED. The final status
identifies the outcome, and the database uniqueness constraint guarantees a single
stored finalization event per application. The payload omits password hashes and
credentials, as well as application descriptions and decision comments.

### Observability (bonus)

The relay uses structured log fields eventId, applicationId, retryCount,
retryDelaySeconds and a bounded error reason. For illustration, pending backlog and
oldest pending age can be queried from the outbox table; broker health comes from
the existing actuator health endpoint. SENT log messages describe the broker
confirmation and planned update, not proof of a DB commit. A production service
should alert on pending-event age/backlog and add publisher success/retry metrics,
dead-letter handling and retention for SENT rows.

## Verification and further reading

- [Automated testing](testing.md): real PostgreSQL transactional tests,
  real RabbitMQ publisher tests, unit tests of failure modes and concurrent
  relay locking.
- [Manual smoke tests](smoke-tests.md): demonstrate normal delivery and recovery
  after stopping and restarting the broker without restarting the backend.
- [Local development](local-development.md): starting infrastructure and
  verifying migrations.

RabbitMQ is chosen over Kafka because this small service needs durable
notification messages, not a replayable event-stream platform. PostgreSQL's
transactional outbox resolves local atomicity without a distributed transaction.
The trade-offs are broker operations, eventual publication and consumer
idempotency.
