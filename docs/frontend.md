# Angular frontend design

## Scope

The four screens are sign-in, application list, application creation and
application details with decision history. The UI is intentionally focused on the
assignment's requester and approver workflows. It does not administer users, roles
or notification consumers.

## Architecture

- Standalone Angular components and Angular Router.
- Signals for simple local UI state and the authenticated identity; no global
  state management library is needed.
- Typed Reactive Forms, HttpClient, and small feature-specific services.
- Explicit TypeScript interfaces aligned with the backend DTOs.
- Global reusable CSS and a status-badge component; no additional UI library.
- The backend calculates required approvers, owns all validation, authorizes
  actions and persists decisions. The frontend displays authoritative data and
  cannot change the approval rules.

The list uses GET /api/v1/applications with the status (when selected), page
and size parameters. Detail responses include the approval count and decision
history; the list does not issue extra requests per row. Category/cost-center
reference lists are requested from the backend. A category change clears the
existing selection and cancels an outstanding reference request.

The create request contains only client-controlled fields. The authenticated
requester, required approvals, status and IDs are assigned server-side.
The client accepts an ISO currency code; actual currency validation and the
nominal approval threshold are backend responsibilities.

The decision screen disables action for finalized applications, requesters,
self-decisions or users who already decided. Confirmation prevents accidental
submissions, and buttons are disabled during requests. After recording a
decision the screen reads the current detail again instead of calculating the
status or approval count locally.

## Authentication and CSRF

A login form verifies the entered Basic credentials with GET /api/v1/me.
On success AuthService holds the identity and encoded Authorization header only
in memory. Basic credentials are never saved to localStorage, sessionStorage,
a URL or a cookie by the frontend. Sign-out clears local authentication and
navigates to the login page; page refresh also requires a new sign-in.

The auth interceptor adds Basic credentials only to relative /api/v1/ URLs,
not to external requests. An authenticated API 401 clears the identity and
redirects to login. A failed initial login is handled by the login form.

The backend uses HttpSessionCsrfTokenRepository, so the default Angular
cookie-based XSRF strategy is replaced by the explicit CSRF interceptor.
Before each unsafe API request, the interceptor executes GET /api/v1/csrf with
the same Basic credentials and browser session cookie. It sends the returned
token in X-CSRF-TOKEN. A failed token lookup prevents the write. A changed
sign-in during token retrieval prevents an obsolete write. The frontend does
not retry POST requests automatically; a failed write may have reached the
server. The user should refresh detail before retrying an ambiguous decision.

Angular route guards and disabled/hidden buttons serve as user interface
affordances only. Spring Security and service-level checks are authoritative.
No backend CSRF protection is disabled by the custom client interceptor.

## Delivery

The development proxy forwards relative API requests to the local backend.
The Nginx container performs the same reverse proxy and serves the production
static bundle. Browser requests are same-origin in both environments, so no
CORS relaxation is required. The additional compose.frontend.yaml extends the
existing stack; no database, broker, environment variable or backend setting
is overwritten. See [frontend README](../frontend/README.md).

## Verification

The frontend test suite uses Angular TestBed and Vitest:

- Basic login success/failure, both roles, logout and API 401 behavior.
- Relative API credential scoping, CSRF on create/decision, no unnecessary
  CSRF GET for safe reads, failed token retrieval and sign-out race handling.
- Dependent cost center selection and cancellation of outdated responses.
- Invalid form data and permitted create request fields.
- Server-side paging and resetting the page when changing filters.
- Decision rules for both roles, duplicates, self-decisions and final states.
- Confirmation, a decision write followed by detail and history refresh.

These are isolated/component tests with mocked HTTP. The existing backend
security/workflow tests execute against a real PostgreSQL database. The manual
frontend workflow in the frontend README is the final cross-component check.

## Trade-offs and limitations

- Authentication is intentionally simple HTTP Basic; the Authorization header
  is an in-memory credential, not an encrypted token. Production deployments
  require HTTPS and robust identity management. Refresh requires signing in
  again. Clearing this frontend's memory is not server-side credential
  revocation; the backend checks credentials on every request.
- No user administration, self-registration, role editing or password reset.
  Accounts and authorities can be provisioned by administrators without
  restarting the service.
- No automatic approval updates, live push or in-app notification inbox.
  Refresh reads current workflow state without adding WebSocket/SSE complexity.
- Offset pagination can shift when concurrent inserts occur between requests.
- A user may observe stale data until refreshing. Backend conflict checks
  prevent duplicate or late decisions regardless of the frontend.
- No currency conversion, client-side business rule override or additional
  limits on how many approvers an amount may require.
- Frontend and backend are bound to loopback in the provided local deployment;
  local demo credentials must not be used in a public deployment.
