# REST API Documentation — OpenAPI / Swagger UI

## Overview

The service uses springdoc-openapi to generate the OpenAPI specification
from Spring MVC controllers, request/response DTOs, validation annotations
and explicit API descriptions.

Swagger UI provides an interactive interface for exploring and testing
the REST API independently of the Angular frontend.

## Dependencies

The following dependency is configured in `backend/pom.xml`:

```xml
<dependency>
    <groupId>org.springdoc</groupId>
    <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
    <version>2.10.2</version>
</dependency>
```

The springdoc 2.x release line is compatible with Spring Boot 3.x.

## Configuration

OpenAPI is configured in
`backend/src/main/resources/application.yml`:

```yaml
springdoc:
  paths-to-match: /api/v1/**
  override-with-generic-response: false
  swagger-ui:
    persist-authorization: false
    disable-swagger-default-url: true
```

| Property | Purpose |
| --- | --- |
| `paths-to-match` | Restricts the documented endpoints to the business REST API |
| `override-with-generic-response` | Prevents unrelated global exception responses from being automatically added to every operation |
| `persist-authorization` | Prevents Swagger UI from persisting authorization across page reloads |
| `disable-swagger-default-url` | Disables the default demonstration API specification |

## Implementation

`OpenApiConfig` defines the API metadata, HTTP Basic security scheme
and security requirements.

An `OpenApiCustomizer` documents the required `X-CSRF-TOKEN`
header for POST operations and common authentication and authorization
response codes.

REST controllers use OpenAPI annotations to describe operations,
parameters, expected responses and business restrictions.

OpenAPI documentation describes the existing REST contract. It does
not enforce authentication, authorization or business rules itself.

## Available Endpoints

Once the backend is running, the documentation is available at:

| URL | Purpose |
| --- | --- |
| [Swagger UI](http://localhost:8080/swagger-ui.html) | Interactive REST API documentation |
| [OpenAPI JSON](http://localhost:8080/v3/api-docs) | Machine-readable JSON specification |
| [OpenAPI YAML](http://localhost:8080/v3/api-docs.yaml) | Machine-readable YAML specification |

See [Local development](local-development.md) or the
[main README](../README.md) for application startup instructions.

## Security Model

Swagger UI and the OpenAPI specification are accessible without
authentication for convenient local development and review.

Only GET requests to the documentation endpoints and Swagger UI
resources are permitted publicly.

Business endpoints remain protected by:

- HTTP Basic authentication.
- Spring Security role-based authorization.
- Object-level access restrictions.
- Backend business validation.
- CSRF protection for write operations.

Swagger UI does not bypass any existing security rules.

## HTTP Basic Authentication

The OpenAPI security scheme uses HTTP Basic authentication.
The Swagger UI **Authorize** button allows users to provide their
credentials when executing protected API requests.

Authentication is verified independently for each request.

The authenticated user's identity and authorities are retrieved
from PostgreSQL through Spring Security JDBC authentication.

Swagger UI does not persist authorization on page reload.

For details about authentication and access rules, see
[Authentication and authorization](security.md).

## CSRF Protection

The backend uses `HttpSessionCsrfTokenRepository` to store the
CSRF token in an HTTP session.

Before executing a POST request, a Swagger UI user must:

1. Authenticate using HTTP Basic authentication.
2. Execute `GET /api/v1/csrf`.
3. Copy the returned token.
4. Insert the token into the `X-CSRF-TOKEN` header field
   of the POST operation.
5. Keep the same browser session.

The browser automatically handles the corresponding session cookie.

The OpenAPI customizer documents the CSRF header as a required
parameter for both write operations:

- `POST /api/v1/applications`
- `POST /api/v1/applications/{id}/decisions`

CSRF protection is deliberately retained rather than disabled
to simplify Swagger UI usage.

The token is entered manually because the backend uses a
session-backed CSRF token rather than a JavaScript-readable
CSRF cookie.

No custom Swagger JavaScript or backend CSRF exception is required.

## HTTP Response Codes

| Status | Meaning |
| --- | --- |
| 200 OK | Successful read operation |
| 201 Created | Investment application or decision created |
| 400 Bad Request | Invalid input or validation failure |
| 401 Unauthorized | Missing or invalid authentication |
| 403 Forbidden | Insufficient permissions, invalid CSRF token or prohibited self-decision |
| 404 Not Found | Resource does not exist or is outside the requester's access scope |
| 409 Conflict | Duplicate decision or application already finalized |

A POST request without a valid CSRF token may return 403 before
authentication is evaluated.

## Automated Tests

The OpenAPI and Swagger integration is covered by
`SecurityIntegrationTest`.

Run the focused tests from the `backend` directory:

```powershell
.\mvnw.cmd "-Dtest=SecurityIntegrationTest" test
```

The tests verify that:

- Swagger UI and OpenAPI documentation are accessible.
- Business endpoints remain protected.
- The generated specification contains the HTTP Basic security scheme.
- The implemented API operations are documented.
- Both POST operations require a CSRF header in the specification.
- Missing or invalid CSRF tokens are rejected by the backend.
- Valid credentials and a valid CSRF token allow authorized operations.
- A CSRF token cannot be used without its associated session.

For the complete test strategy, see [Automated testing](testing.md).

## Manual End-to-End Testing

See [Manual Swagger E2E testing](swagger.md) for a complete walkthrough,
including:

- Requester authentication.
- Reference data retrieval.
- CSRF token acquisition.
- Investment application creation.
- Status filtering and pagination.
- Approval by two distinct approvers.
- Decision history verification.
- Negative security and business-rule scenarios.

## Design Decisions and Trade-offs

- OpenAPI documentation is generated from the implementation
  rather than maintaining a separate static specification manually.
- Swagger UI is enabled for local development and review.
- Existing HTTP Basic authentication and CSRF protection are preserved.
- Manual CSRF token entry avoids introducing additional custom
  Swagger JavaScript or weakening backend security.

The main trade-off is that Swagger UI requires an additional manual
step before executing write operations. The Angular frontend handles
this process automatically.

## Production Considerations, Further Improvements

Swagger UI and OpenAPI documentation should be restricted to authorized
users or disabled in a production environment.

They can be disabled through configuration:

```yaml
springdoc:
  api-docs:
    enabled: false
  swagger-ui:
    enabled: false
```


Production deployments should use HTTPS and appropriate identity management.
Public demo credentials must not be used.