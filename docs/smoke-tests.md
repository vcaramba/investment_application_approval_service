# Manual end-to-end testing (Windows PowerShell)

These scenarios verify the running local backend, PostgreSQL and RabbitMQ
together. They complement the [automated test suite](testing.md). The instructions
describe expected results; each scenario should be executed in the actual
environment to confirm them.

## Available scripts

All scripts are located in `backend/scripts/`.

| Script | Purpose |
| --- | --- |
| run-local.ps1 | Loads local environment variables and starts the backend |
| seed-demo-users.sql | Explicitly seeds local demonstration accounts |
| api-session.ps1 | Defines the authenticated API-session helper |
| new-test-ia.ps1 | Creates a test application, fetching category and cost-center IDs |
| submit-test-decision.ps1 | Records APPROVE or REJECT for a specified IA |

## Prerequisites

Follow [local development](local-development.md): start healthy PostgreSQL
and RabbitMQ containers, run the backend locally, verify Flyway versions 1–4,
and seed demo accounts. Keep the backend running in a separate terminal.
Run the commands below from the repository root in the **same** PowerShell
session so that the helper function and variables remain available.

The demo credentials are for loopback-only local development. Do not send Basic
credentials over unencrypted remote HTTP or seed demo users into a shared/
production environment.

## 1. Initialize authenticated API sessions

Dot-source the helper to load its function into the current terminal:

```powershell
. .\backend\scripts\api-session.ps1

$requester = New-ApiSession "requester1" "LocalDemo-requester1!"
$approver = New-ApiSession "approver2" "LocalDemo-approver2!"
```

Each object contains Basic authentication headers, a CSRF token and the
associated session cookie. Use distinct identities and sessions for creation
and approval.

## 2. Successful notification delivery

Create a fresh IA for 500 EUR (one approval required):

```powershell
$normalIA = .\backend\scripts\new-test-ia.ps1 `
    -Requester $requester `
    -Title "RabbitMQ normal flow" `
    -Amount 500

$normalIA
```

Expected status PENDING, requiredApprovals 1 and requester requester1.
Verify that no event exists before finalization:

```powershell
docker compose exec postgres psql -U investment -d investment -c "SELECT id, status FROM outbox_events WHERE application_id = $($normalIA.id);"
```

Expected: zero rows.

Approve the IA as the independent approver:

```powershell
$result = .\backend\scripts\submit-test-decision.ps1 `
    -Approver $approver `
    -ApplicationId $normalIA.id `
    -Decision APPROVE

$result
```

Expected: APPROVED and receivedApprovals 1. Wait a few seconds and check:

```powershell
docker compose exec postgres psql -U investment -d investment -c "SELECT id, application_id, status, retry_count, published_at FROM outbox_events WHERE application_id = $($normalIA.id);"
```

Expected on the healthy path: exactly one event, SENT status, retry_count 0,
and non-null published_at.

Check the queue:

```powershell
docker compose exec rabbitmq rabbitmqctl list_queues name messages_ready messages_unacknowledged
```

The `investment.notifications` queue may already contain messages from earlier
tests, so do not equate total queue depth with the event count of this IA.
Open [RabbitMQ Management UI](http://localhost:15672), sign in with the broker
credentials from .env, and navigate to Queues and Streams →
investment.notifications. Inspect a message with requeue enabled to keep it
available. Verify that the JSON eventId matches the relevant outbox row ID and
that applicationId and status match this application.

SENT means the broker accepted and routed the publication, not that an external
notification consumer has processed it.

## 3. Failure and recovery

Stop only the broker:

```powershell
docker compose stop rabbitmq
```

Keep PostgreSQL and the locally running backend alive. Create a different IA:

```powershell
$outageIA = .\backend\scripts\new-test-ia.ps1 `
    -Requester $requester `
    -Title "RabbitMQ recovery test" `
    -Amount 500

$result = .\backend\scripts\submit-test-decision.ps1 `
    -Approver $approver `
    -ApplicationId $outageIA.id `
    -Decision APPROVE

$result
```

Expected APPROVED even while RabbitMQ is unavailable. The business request does
not wait for the broker.

Check the event:

```powershell
docker compose exec postgres psql -U investment -d investment -c "SELECT id, application_id, status, retry_count, published_at, next_attempt_at FROM outbox_events WHERE application_id = $($outageIA.id);"
```

After at least one failed relay attempt, expect one event with PENDING status,
retry_count greater than 0, published_at NULL and a future next_attempt_at.
Immediately after approval, retry_count may still be 0 until the async worker
tries to publish. Confirm the retry warning in backend logs. Note the event ID.

Restore only the broker:

```powershell
docker compose up -d rabbitmq
docker compose ps
```

Wait until RabbitMQ is healthy and the scheduled retry is due. There is no need
to restart the backend, edit the database or create another decision. Maximum
scheduled retry delay is five minutes (broker startup and network waits can add
time).

Repeat the outbox query. Confirm the same event ID is now SENT, published_at
is populated, retry_count retains the failed attempts, and the matching
message is in RabbitMQ. A retry does not create another outbox row. A duplicate
message is still possible if an earlier attempt reached the broker but its
confirmation or database commit failed.

## 4. Optional rejection scenario

With RabbitMQ healthy, verify a newly created pending IA can be rejected
and emits the same versioned event type with status REJECTED.

```powershell
$rejectIA = .\backend\scripts\new-test-ia.ps1 `
    -Requester $requester `
    -Title "RabbitMQ rejection test" `
    -Amount 2500

$result = .\backend\scripts\submit-test-decision.ps1 `
    -Approver $approver `
    -ApplicationId $rejectIA.id `
    -Decision REJECT

$result

docker compose exec postgres psql -U investment -d investment -c "SELECT id, status, payload FROM outbox_events WHERE application_id = $($rejectIA.id);"
```

A single rejection finalizes this IA even though three approvals would otherwise
be required. After a successful relay attempt, expect SENT in the outbox and
REJECTED in the payload. This is a new application, not an already finalized
one.

## Expected results

| Scenario | Application status | Outbox state |
| --- | --- | --- |
| Application created / partial approval | PENDING | No finalization event |
| Final approval with broker available | APPROVED | SENT after publication |
| Final rejection with broker available | REJECTED | SENT after publication |
| Final approval with broker stopped | APPROVED | PENDING; retries scheduled |
| Broker restored | APPROVED | Same event becomes SENT |

The scenarios demonstrate the transactional outbox's separation of business
commit from broker delivery, retry behavior and eventual publication. They
do not establish exactly-once delivery or successful external notification.
