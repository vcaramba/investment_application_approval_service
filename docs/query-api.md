# Application list and detail API

Both endpoints require HTTP Basic authentication and either REQUESTER or
APPROVER authority. GET requests do not require a CSRF token.

## REST contract

### List applications

GET /api/v1/applications?status=PENDING&page=0&size=20

- status: optional, one of PENDING, APPROVED, REJECTED, or omitted for all statuses.
- page: zero-based, default 0.
- size: default 20, minimum 1 and maximum 100.
- Sorting is fixed to createdAt DESC, id DESC (newest first; deterministic ties).
- No client-supplied requester or authorization flag is accepted as authoritative.

The response is a stable DTO rather than the direct serialization of Spring Data
Page. Each element of content uses the existing InvestmentApplicationResponse
contract. Detailed decision history and receivedApprovals are returned by the
detail endpoint, not the list.

Example:

```json
{
  "content": [
    {
      "id": 42,
      "title": "New laptops",
      "description": "Replacement",
      "amount": 2000.00,
      "currency": "EUR",
      "category": {"id": 1, "name": "IT"},
      "costCenter": {"id": 1, "name": "Infrastructure", "categoryId": 1},
      "requester": "requester1",
      "status": "PENDING",
      "requiredApprovals": 2,
      "createdAt": "2026-12-16T08:30:00Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "first": true,
  "last": true
}
```

A page beyond the result range returns 200 with an empty content array and
pagination metadata. Invalid status, nonnumeric parameters, negative page,
unsupported offset or size outside 1–100 produce HTTP 400.

### Get application details

GET /api/v1/applications/{id}

Example response:

```json
{
  "application": {
    "id": 42,
    "title": "New laptops",
    "description": "Replacement",
    "amount": 2000.00,
    "currency": "EUR",
    "category": {"id": 1, "name": "IT"},
    "costCenter": {"id": 1, "name": "Infrastructure", "categoryId": 1},
    "requester": "requester1",
    "status": "PENDING",
    "requiredApprovals": 2,
    "createdAt": "2026-12-16T08:30:00Z"
  },
  "receivedApprovals": 1,
  "decisions": [
    {
      "id": 7,
      "approver": "approver1",
      "decision": "APPROVE",
      "comment": "Investment justified",
      "createdAt": "2026-12-16T08:35:00Z"
    }
  ]
}
```

Decision history is chronological, with ID as the tie-breaker. Only APPROVE
decisions count towards receivedApprovals. An application with no decisions
has receivedApprovals 0 and an empty decisions array.

## Ownership and access

- A requester without APPROVER authority can list and read only their own
  applications.
- A user with the ROLE_APPROVER authority can list and read all applications,
  including a dual-role user.
- Missing and inaccessible application IDs both return 404, to avoid revealing
  existence to users without access.
- Requester/approver identity and role are extracted from Authentication, not
  supplied by query parameters.

## Design choices

Pagination, status and requester filtering execute in PostgreSQL, not in Java.
EntityGraph fetches the two to-one reference associations for read DTO mapping,
reducing lazy-loading queries for category/cost center. Decisions are not
collection-fetched on the paged list; this avoids multiplying result rows.

The query service uses read-only REPEATABLE_READ transactions in PostgreSQL
to keep page counts and application/history reads on a consistent snapshot
within a request. Separate requests can observe different committed snapshots;
offset pagination does not guarantee a consistent multi-page browsing session
under concurrent inserts. Reads do not acquire an explicit pessimistic write lock.

The test service constructed inside DataJpaTest verifies filtering, ordering and
history against PostgreSQL. Standalone MockMvc tests verify HTTP mapping,
role-derived scope and errors. The full-context security tests additionally
exercise real authorization. See [automated testing](testing.md).

## Manual queries

From the repository root, initialize the local demo sessions as described in
[smoke tests](smoke-tests.md):

```powershell
$base = "http://localhost:8080/api/v1"

$list = Invoke-RestMethod "$base/applications?page=0&size=20" -Headers $requester.Headers
$list.content | Format-Table id, title, status, requiredApprovals
$list | Select-Object page, size, totalElements, totalPages

Invoke-RestMethod "$base/applications?status=PENDING&page=0&size=10" -Headers $approver.Headers

if ($list.content.Count -gt 0) {
    $id = $list.content[0].id
    $details = Invoke-RestMethod "$base/applications/$id" -Headers $requester.Headers
    $details | ConvertTo-Json -Depth 6
}
```

Compare results for a requester-only user and an approver. An unknown or another
user's IA is not exposed to a requester-only account.
