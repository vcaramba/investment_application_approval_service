# Investment application creation and reference data

## Endpoints

| Method | Path | Successful result |
| --- | --- | --- |
| GET | /api/v1/categories | 200, categories sorted by name |
| GET | /api/v1/categories/{id}/cost-centers | 200, cost centers sorted by name; 404 for missing category |
| POST | /api/v1/applications | 201, new application with PENDING status |

Reference reads require either REQUESTER or APPROVER. Application creation
requires REQUESTER and a valid CSRF token. A dual-role user can create an IA.

### Create request

```json
{
  "title": "New laptops",
  "description": "Replacement of old equipment",
  "amount": 2500.00,
  "currency": "EUR",
  "categoryId": 1,
  "costCenterId": 1
}
```

Use IDs obtained from reference endpoints; example IDs are illustrative.

| Field | Validation |
| --- | --- |
| title | Nonblank, maximum 200 characters; trimmed before persistence |
| description | Nonblank, maximum 10,000 characters |
| amount | 0.01 to 9999999999.99, at most ten integer digits and two fractional digits |
| currency | Uppercase three-letter code recognized by Java Currency; monetary currency |
| categoryId, costCenterId | Required positive identifiers; cost center must belong to category |

The API does not trust a client-supplied requester, status or approval count.
Identity comes from authentication. The server assigns status PENDING,
calculates required approvals, and sets ID and creation timestamp.

### Example 201 response

```json
{
  "id": 42,
  "title": "New laptops",
  "description": "Replacement of old equipment",
  "amount": 2500.00,
  "currency": "EUR",
  "category": {"id": 1, "name": "IT"},
  "costCenter": {"id": 1, "name": "Infrastructure", "categoryId": 1},
  "requester": "requester1",
  "status": "PENDING",
  "requiredApprovals": 3,
  "createdAt": "2026-01-01T10:00:00Z"
}
```

## Calculation and business assumptions

`requiredApprovals = ceil(amount / 1000)`.

The calculation uses BigDecimal with ceiling rounding, not floating-point
arithmetic. Examples:

| Amount | Required approvals |
| ---: | ---: |
| 0.01 | 1 |
| 1000.00 | 1 |
| 1000.01 | 2 |
| 2500.00 | 3 |
| 10000.01 | 11 |

All currencies use the same nominal threshold; no currency conversion or
currency-specific rounding is performed. Extra fractional digits are rejected
rather than silently rounded. The application stores only the cost-center
foreign key; category is derived through it. There is no cap on requirements
based on the count of existing approvers.

## Creation flow

1. Controller validates the request and forwards the authenticated principal.
2. Transactional service validates the currency and category/cost-center pair.
3. ApprovalCalculator computes the threshold.
4. JPA persists a new PENDING application.
5. The service maps the entity to a response DTO inside the transaction.

Invalid inputs and a missing/mismatched category/cost center in a create request
return HTTP 400. Validation errors include a ProblemDetail response with field
violations when available. Security failures are handled separately by Spring
Security (e.g. 401 for invalid credentials on a protected GET, 403 for wrong
role or missing CSRF on a write).

## Verification

- [Automated tests](testing.md): ApprovalCalculatorTest,
  CreateInvestmentApplicationRequestTest, InvestmentApplicationControllerTest,
  InvestmentApplicationCreationTest.
- [Manual smoke tests](smoke-tests.md): use the authenticated
  `new-test-ia.ps1` helper to create a fresh PENDING IA.
- [Query API](query-api.md) documents how to retrieve the created application.
