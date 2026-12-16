# Approval workflow

## REST contract

`POST /api/v1/applications/{id}/decisions`

Requires APPROVER and a valid CSRF token. The application ID is in the URL;
the approver is taken from the authenticated principal, not the request body.

```json
{
  "decision": "APPROVE",
  "comment": "Investment justified"
}
```

Decision is required and must be APPROVE or REJECT. Comment is optional and
limited to 2,000 characters.

Example 201 response after the first approval of an IA requiring two approvals:

```json
{
  "applicationId": 42,
  "status": "PENDING",
  "requiredApprovals": 2,
  "receivedApprovals": 1,
  "decision": {
    "id": 7,
    "approver": "approver1",
    "decision": "APPROVE",
    "comment": "Investment justified",
    "createdAt": "2026-01-01T10:05:00Z"
  }
}
```

| Result | HTTP status |
| --- | --- |
| Decision recorded | 201 |
| Invalid input | 400 |
| Wrong role / self-decision / invalid CSRF token | 403 |
| Application not found | 404 |
| Duplicate decision or application already finalized | 409 |

Unauthenticated requests are denied; a write missing its CSRF token may return
403 before authentication is processed. Service/controller errors use Spring
ProblemDetail; security-filter errors are not guaranteed to have that shape.

## Business rules

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> PENDING: Partial approval
    PENDING --> APPROVED: Required distinct approvals reached
    PENDING --> REJECTED: One rejection
    APPROVED --> [*]
    REJECTED --> [*]
```

- Each approver can record one decision per application.
- No one can approve or reject their own IA, including dual-role users.
- The first eligible rejection immediately changes PENDING to REJECTED, even
  if one or more approvals were previously recorded.
- Only APPROVE decisions contribute to receivedApprovals.
- Final statuses are immutable; no further decisions are accepted.
- Prior decisions remain part of the application history.
- IA creation does not require the current number of eligible approvers to
  meet the threshold. Additional approvers can be provisioned later.

## Transaction and concurrency design

`ApprovalService.recordDecision`:

1. Starts a transaction and obtains a pessimistic write lock on the IA row.
2. Rejects self-decisions, finalized applications and duplicate decisions.
3. Inserts the new decision and counts approvals.
4. Updates the managed IA status if the decision is terminal.
5. Calls OutboxWriter if and only if the IA leaves PENDING.
6. Maps the response; commits the decision, status and optional outbox event
   in one local PostgreSQL transaction.

PostgreSQL's default READ COMMITTED isolation plus the parent-row write lock
serializes decisions on one application. The unique constraint on
(application_id, approver) is a second safeguard. All decision-writing paths must
follow this lock protocol. JPA dirty checking persists status changes.
An outbox insertion or serialization failure rolls back the workflow transaction.
No RabbitMQ communication happens within this business transaction.

The message is sent asynchronously by the [outbox relay](notification-outbox.md);
historical applications finalized before the outbox implementation are not
retroactively emitted.

## Verification

The shared PostgreSQL integration tests exercise workflow rules and concurrent
decisions. ApprovalConcurrencyTest commits fixtures, starts independent worker
transactions, verifies the final state and outbox event count, and cleans up.
The full-context security and outbox tests verify real Spring beans and
transaction boundaries. See [automated testing](testing.md).

For manual testing, use independent identities and
`submit-test-decision.ps1` as described in [smoke tests](smoke-tests.md).
