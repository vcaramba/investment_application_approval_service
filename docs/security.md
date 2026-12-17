# Authentication and authorization

## Authentication design

HTTP Basic authentication with PostgreSQL-backed accounts is used for this
small two-role service. No custom password comparison or JWT issuance is
implemented.

- Spring Security extracts credentials from the Authorization header.
- DaoAuthenticationProvider delegates user lookup to JdbcUserDetailsManager,
  which reads the Flyway-managed users and authorities tables using the existing
  DataSource.
- BCryptPasswordEncoder validates the submitted password against the stored
  salted hash. Disabled accounts are not authenticated.
- An authenticated principal and authorities are made available to controllers.

Authentication is checked on every request; it is not persisted in an HTTP
session. The API deliberately retains a session-backed CSRF token for browser
clients, so the overall API is not completely stateless. HTTP Basic provides
no encryption of credentials: HTTPS is required outside loopback-only local
development. Credentials and Authorization headers must not be logged.

## Database model and local demo accounts

V3 creates two tables: users (username, password hash, enabled) and authorities
(username, authority). The latter supports multiple roles per account.
Role names use the ROLE_ prefix in storage and omit it in /api/v1/me.

A separate local-only SQL seed creates the following accounts:

| Username | REQUESTER | APPROVER |
| --- | --- | --- |
| requester1, requester2 | Yes | No |
| approver1 | Yes | Yes |
| approver2 through approver10 | No | Yes |

A fresh demo database contains 12 users and 13 authority rows. There are ten
approver-capable accounts in total, not a limit on the approval threshold.

Local demo passwords follow the pattern `LocalDemo-<username>!`, for example
`LocalDemo-requester1!`. These intentionally public demo credentials **must
never be installed on a publicly reachable, shared or production database**.

Run the seed after Flyway using [local development](local-development.md). Existing
password hashes and enabled flags are preserved. For a database initialized with
the earlier demo seed, the original unchanged approver1 receives the REQUESTER
authority if its original hash and APPROVER role still match; a rotated or
unrelated account is not silently granted additional access. Account provisioning
outside the demo is an administrator responsibility; there is no registration
or account-administration API.

## Role-based access

Roles are not mutually exclusive and the same user may act as requester and
approver. The service prevents both kinds of self-decision regardless of role.

| Operation | Unauthenticated | REQUESTER only | APPROVER only | Both roles |
| --- | --- | --- | --- | --- |
| GET /actuator/health (and subpaths) | Allowed | Allowed | Allowed | Allowed |
| GET Swagger UI and OpenAPI documentation | Allowed | Allowed | Allowed | Allowed |
| GET /api/v1/me, /api/v1/csrf | Denied | Allowed | Allowed | Allowed |
| GET categories and cost centers | Denied | Allowed | Allowed | Allowed |
| GET application list/detail | Denied | Own only | All | All |
| POST applications | Denied | Allowed | Denied | Allowed |
| POST decisions on another user's IA | Denied | Denied | Allowed* | Allowed* |
| POST decisions on own IA | Denied | Denied | Denied | Denied |
| GET /actuator/metrics (and subpaths) | Denied | Denied | Allowed | Allowed |
| Other routes | Denied | Denied | Denied | Denied |

*Subject to workflow constraints: pending IA, distinct approver, no duplicate
decision, valid request and CSRF token.

Requester/approver usernames come from the authenticated principal. The
requester-only query scope is enforced in the service and database query.
Access to another user's IA returns the same 404 response as a nonexistent
IA. The frontend is not a security boundary: hiding a button does not replace
server-side role and object-level checks.

A failed authentication normally results in 401 on a protected GET; a wrong
role or business self-decision returns 403. CSRF validation can return 403 for
a write before authentication is processed. Application ProblemDetail errors
and security-filter errors are distinct.

## Identity and CSRF endpoints

`GET /api/v1/me` returns the authenticated user and role list, for example:

```json
{"username":"approver1","roles":["APPROVER","REQUESTER"]}
```

`GET /api/v1/csrf` returns the token and header name, for example:

```json
{"headerName":"X-CSRF-TOKEN","token":"<token>"}
```

Use the header name returned by the endpoint rather than hardcoding one.
For write requests, send Basic credentials, the returned CSRF header/token,
and the same session cookie. Do not mix sessions between users. The
`api-session.ps1` helper implements this flow for local testing.
See [smoke tests](smoke-tests.md) and [Swagger UI](openapi.md). The Angular
frontend uses a same-origin development proxy or Nginx, keeps Basic
credentials in memory, and obtains a CSRF token before each write.
See [frontend design](frontend.md). No backend CSRF exception is introduced.

## API documentation

GET requests to the Swagger UI and OpenAPI documentation are allowed without
authentication for the local demo. The actual API remains protected. Swagger
UI uses HTTP Basic credentials and an explicitly entered CSRF token for each
write; it has no additional authorization permissions. See
[Swagger UI](openapi.md) for the setup, verification steps and production
documentation restrictions.

## Verification and trade-offs

SecurityIntegrationTest uses real HTTP Basic credentials, real PostgreSQL
accounts and BCrypt hashes with MockMvc, including wrong/missing passwords,
role restrictions, enabled status, dynamic new accounts, CSRF, ownership
and dual-role self-decision checks. See [automated testing](testing.md).

This design deliberately avoids self-registration, account administration UI,
password reset, SSO, token lifecycle management and a production TLS setup.
A production deployment should use HTTPS, private provisioned identities or a
managed identity provider, rate limiting/brute-force defenses, and appropriate
security monitoring. Account usernames are stable audit identifiers in the
workflow tables; deletion, renaming or reuse are not supported by this API.
