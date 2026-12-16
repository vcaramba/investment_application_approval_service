## Testing the API with Swagger UI (manual E2E testing)

Swagger UI provides interactive REST API documentation and allows reviewers
to test the investment application workflow without the frontend.

### Prerequisites

- PostgreSQL and RabbitMQ are running.
- The backend application is running.
- Demo users have been seeded into the database.

Open [Swagger UI](http://localhost:8080/swagger-ui.html).

The OpenAPI specification is also available in:
- [JSON format](http://localhost:8080/v3/api-docs)
- [YAML format](http://localhost:8080/v3/api-docs.yaml)

### 1. Authenticate as a requester

Click **Authorize** and enter the demo credentials:

| Username | Password |
|---|---|
| `requester1` | `LocalDemo-requester1!` |

Execute `GET /api/v1/me` to verify the authenticated identity.

Expected response: `200 OK`.

```json
{
  "username": "requester1",
  "roles": ["REQUESTER"]
}
```

### 2. Retrieve reference data

Execute the following endpoints:

- `GET /api/v1/categories`
- `GET /api/v1/categories/{id}/cost-centers`

Select a category and a cost center belonging to that category.

### 3. Obtain a CSRF token

Execute `GET /api/v1/csrf`.

Expected response: `200 OK`.

```json
{
  "headerName": "X-CSRF-TOKEN",
  "token": "<csrf-token>"
}
```

Copy the value of the `token` field without quotation marks.

Swagger UI runs in the browser, which automatically handles the
session cookie. The CSRF token must be entered manually in the
`X-CSRF-TOKEN` header for POST requests.

### 4. Create an investment application

Open `POST /api/v1/applications` and click **Try it out**.

Paste the CSRF token into the `X-CSRF-TOKEN` header field.

Example request body:

```json
{
  "title": "Laptop replacement",
  "description": "Replacement of old equipment",
  "amount": 1500.00,
  "currency": "EUR",
  "categoryId": 1,
  "costCenterId": 1
}
```

Replace the category and cost center IDs with valid values obtained
in step 2.

Expected result: `201 Created`.

- Status: `PENDING`
- Required approvals: `2`
- Requester: `requester1`

Save the returned application ID for the following steps.

### 5. Authenticate as an approver

Click **Authorize**, log out of the requester account and authenticate
using the following credentials:

| Username | Password |
|---|---|
| `approver2` | `LocalDemo-approver2!` |

Execute `GET /api/v1/me` to verify the identity.

```json
{
  "username": "approver2",
  "roles": ["APPROVER"]
}
```

Execute `GET /api/v1/csrf` again to obtain a CSRF token for the
current browser session.

### 6. List pending applications

Execute `GET /api/v1/applications` with the following parameters:

| Parameter | Value |
|---|---|
| `status` | `PENDING` |
| `page` | `0` |
| `size` | `20` |

Find the previously created application.

### 7. Record the first approval

Open `POST /api/v1/applications/{id}/decisions`.

Provide the application ID, the CSRF token in the `X-CSRF-TOKEN`
header and the following request body:

```json
{
  "decision": "APPROVE",
  "comment": "Budget confirmed"
}
```

Expected result: `201 Created`.

- Status: `PENDING`
- Required approvals: `2`
- Received approvals: `1`

### 8. Record the second approval

Log out of the current account and authenticate as another approver.

| Username | Password |
|---|---|
| `approver3` | `LocalDemo-approver3!` |

Verify the identity using `GET /api/v1/me` and obtain a fresh
CSRF token using `GET /api/v1/csrf`.

Execute `POST /api/v1/applications/{id}/decisions` for the
same application:

```json
{
  "decision": "APPROVE",
  "comment": "Investment approved"
}
```

Expected result: `201 Created`.

- Status: `APPROVED`
- Required approvals: `2`
- Received approvals: `2`

The final status transition also creates a notification event
through the transactional outbox mechanism.

### 9. Verify the decision history

Execute `GET /api/v1/applications/{id}`.

Verify that:

- The application status is `APPROVED`.
- Both approvals are present in the decision history.
- Approver identities, comments and decision timestamps are recorded.

### 10. Verify security and business constraints

| Scenario | Expected HTTP status |
|---|---|
| Access a protected GET endpoint without credentials | 401 |
| Submit a POST request without a valid CSRF token | 403 |
| Create an application as an approver-only user | 403 |
| Record a decision as a requester-only user | 403 |
| Record a decision on one's own application | 403 |
| Record a duplicate decision | 409 |
| Record a decision on a finalized application | 409 |
| Access another user's application as a requester-only user | 404 |

All security and business rules are enforced by the backend,
independently of Swagger UI or the frontend.

### Security considerations

Swagger UI and the OpenAPI specification are publicly accessible
in the local development environment. Business endpoints remain
protected by HTTP Basic authentication, role-based authorization,
object-level access restrictions and CSRF validation.

Demo credentials are intended exclusively for local development.
For production deployments, HTTPS must be used and access to
API documentation should be restricted or disabled.

For additional details, see [OpenAPI documentation](docs/openapi.md)
and [Security design](docs/security.md).