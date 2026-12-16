# REST API documentation (OpenAPI / Swagger UI)

Swagger UI is a development/demo client for the REST API, not the Angular
application and not an authentication or authorization mechanism. springdoc
generates the OpenAPI specification from the actual Spring MVC controllers,
request/response DTOs, validation annotations and explicit API descriptions.

## Installation

This patch targets the existing Spring Boot 3.5.x / Spring MVC backend.
In `backend/pom.xml`, add the following inside the existing `<dependencies>`:

```xml
<dependency>
    <groupId>org.springdoc</groupId>
    <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
    <version>2.10.2</version>
</dependency>
```

Do not replace your existing POM: keep Testcontainers, Spring Security,
Flyway, RabbitMQ and all existing dependencies. The springdoc 2.x line is
for Spring Boot 3.x; springdoc 3.x is for Spring Boot 4.x.
See the [springdoc documentation](https://springdoc.org/).

Merge the following top-level properties into
`backend/src/main/resources/application.yml` (do not duplicate an existing
`springdoc:` key or replace the current configuration):

```yaml
springdoc:
  paths-to-match: /api/v1/**
  override-with-generic-response: false
  swagger-ui:
    persist-authorization: false
    disable-swagger-default-url: true
```

Only copy the `backend/src/` and optionally `docs/` files from the patch
into the corresponding directories in your repository. Review any local
changes before replacing the listed controllers, SecurityConfig and
SecurityIntegrationTest. No new database migration, broker or frontend
dependency is needed.

## Run locally

From the repository root, start the usual infrastructure:

```powershell
docker compose up -d postgres rabbitmq
cd backend
.\scripts\run-local.ps1
```

Once Flyway migrations have completed and demo users have been seeded, open:

| URL | Purpose |
| --- | --- |
| http://localhost:8080/swagger-ui.html | Interactive Swagger UI |
| http://localhost:8080/v3/api-docs | OpenAPI JSON |
| http://localhost:8080/v3/api-docs.yaml | OpenAPI YAML |

These URLs assume the usual backend port 8080.

## Security model

- Only GET requests to the Swagger UI assets and OpenAPI documentation routes
  are newly permitted without credentials. Documentation exposes API metadata,
  not application records or credentials.
- Business endpoints retain HTTP Basic authentication on every request.
- Spring Security retains the existing REQUESTER/APPROVER authorization
  rules, and services retain object-level ownership and self-decision checks.
- All existing CSRF protection remains active. Writes require the CSRF token
  from the authenticated endpoint and its corresponding HTTP session cookie.
- Swagger UI does not persist authorization on reload. The application does
  not add a login endpoint or a JWT mechanism.

The OpenAPI Basic scheme adds the Authorize button. The required
`X-CSRF-TOKEN` header is documented for the two POST operations by an
`OpenApiCustomizer`. It is deliberately entered manually because the API
uses `HttpSessionCsrfTokenRepository`, not a JavaScript-readable CSRF cookie.
No backend CSRF exception, token repository change or custom Swagger
JavaScript is required.

## Try the complete workflow from Swagger UI

1. Open Swagger UI and click **Authorize**. Enter the local account
   `requester1` and password `LocalDemo-requester1!` (only if you used the
   original demo seed and have not changed its password). Confirm and close.
2. Execute GET `/api/v1/me`. It should return the username and REQUESTER role.
3. Execute GET `/api/v1/categories` and then GET
   `/api/v1/categories/{id}/cost-centers`. Note the selected category ID and
   one cost center ID belonging to it.
4. Execute GET `/api/v1/csrf`. Copy the value of the response's `token`,
   without surrounding JSON quotes. The response also specifies
   `headerName` (`X-CSRF-TOKEN`). The browser retains the session cookie.
5. Expand POST `/api/v1/applications`, click **Try it out**, paste the token
   into the required `X-CSRF-TOKEN` header field, and set the JSON body.
   For example (replace the IDs with the values from step 3):

   ```json
   {
     "title": "Laptop replacement",
     "description": "Replacement of old equipment",
     "amount": 500.00,
     "currency": "EUR",
     "categoryId": 1,
     "costCenterId": 1
   }
   ```

   Execute: expect HTTP 201 and a PENDING application requiring one approval.
   Save the returned application ID.
6. In Authorize, remove the requester authorization and authorize as
   `approver2` / `LocalDemo-approver2!`. Verify GET `/api/v1/me`.
   Fetch GET `/api/v1/csrf` again, using the current browser session and
   approver credentials.
7. Expand POST `/api/v1/applications/{id}/decisions`, enter the application ID,
   paste the current token in the header field, and enter:

   ```json
   {
     "decision": "APPROVE",
     "comment": "Budget confirmed"
   }
   ```

   Expect HTTP 201 and APPROVED. One REJECT would instead finalize the
   application as REJECTED. Approver-only accounts cannot create applications.
8. Execute GET `/api/v1/applications/{id}` to read the final status and
   decision history. Also try GET `/api/v1/applications` with
   status APPROVED, page 0 and size 20.

If a write returns 403, check the selected user's role, session cookie and
CSRF token. Fetch a fresh token if the session changed or expired. A fresh
token is not a substitute for the correct role. Swagger UI must use the
same origin as the backend; do not copy it to a different host or disable
CSRF to make it work. Basic authentication is suitable for the local demo;
use HTTPS outside loopback-only local development. Demo passwords are public
local-only credentials, not production credentials.

## Automated tests

With Docker Desktop running, from `backend/`:

```powershell
.\mvnw.cmd "-Dtest=SecurityIntegrationTest" test
.\mvnw.cmd clean verify
```

The existing PostgreSQL-backed MockMvc security integration test retains
all earlier cases and includes three new cases:

- Swagger UI, swagger-config and the OpenAPI JSON are accessible, but
  protected API routes and POST validation still enforce authentication/CSRF.
- The generated specification contains the Basic scheme, all seven API
  paths, the required CSRF header on both writes, success response schemas
  and security errors. GET operations do not require the CSRF header.
- With real Basic credentials and the actual CSRF endpoint, an approver
  cannot record a decision using an invalid token or a token without its
  session. The correct token/session pair permits a legitimate rejection
  with a comment.

The original integration tests also cover the real CSRF token for creating
applications, role restrictions, ownership and dual-role self-decisions.

## Production consideration

Swagger is deliberately open for local review. On a shared/production
deployment, restrict documentation access or disable the OpenAPI and UI
endpoints:

```yaml
springdoc:
  api-docs:
    enabled: false
  swagger-ui:
    enabled: false
```

Do not deploy the local demo credentials. This change does not add a
production authentication provider, client-side session management or TLS.
