# 05 API Specification

One table row per endpoint (enough until OpenAPI/springdoc generation is added).
Conventions, applying to every endpoint:

- Base path `/api`; JSON in/out.
- Errors are RFC 9457 `ProblemDetail` (`{"type","title","status","detail"}`) —
  produced by `GlobalExceptionHandler`, never raw stack traces.
- Creation returns **201 + Location header**; state transitions are `POST` on a
  sub-resource (`POST /api/accounts/{id}/freeze`), not PUT of the whole resource.
- IDs are UUIDs; unknown UUID → 404.
- Every endpoint requires `Authorization: Bearer <access token>` except
  register, login and refresh. Missing or invalid token → 401 `ProblemDetail`.
  Identity comes from the token `sub` only — never from a request field (NFR-11).
- 404 covers both "no such resource" and "not yours" — the two responses are
  identical on purpose. 403 would confirm the resource exists.

## Accounts

| Method | Path                          | Request body                                                           | Success                           | Errors                                                                   | FR        |
| ------ | ----------------------------- | ---------------------------------------------------------------------- | --------------------------------- | ------------------------------------------------------------------------ | --------- |
| POST   | `/api/accounts`               | `{type: "CHECKING"\|"SAVINGS", currencyCode: ISO-4217}` | 201 + `Location`, AccountResponse | 400 invalid field; 401 missing/invalid token                                     | FR-ACC-01 |
| GET    | `/api/accounts/{id}`          | -                                                                      | 200, AccountResponse              | 401 missing/invalid token; 404 unknown account or not owned by the caller                                                      | FR-ACC-02 |
| POST   | `/api/accounts/{id}/freeze`   | -                                                                      | 200, AccountResponse              | 401 missing/invalid token; 404 unknown account id or not owned by the caller; 409 freezing a non-active account                | FR-ACC-03 |
| POST   | `/api/accounts/{id}/unfreeze` | -                                                                      | 200 AccountResponse               | 401 missing/invalid token; 404 unknown account id or not owned by the caller; 409 - unfreezing a non-frozen account            | FR-ACC-04 |
| POST   | `/api/accounts/{id}/close`    | -                                                                      | 200, AccountResponse              | 401 missing/invalid token; 404 unknown account id or not owned by the caller; 409 non-zero balance; 409 account already CLOSED | FR-ACC-05 |
| POST | `/api/accounts/{id}/deposit` | AmountRequest | 200, AccountResponse | 401 missing/invalid token; 404 unknown account id or not owned by the caller; 400 non-positive amount; 409 account is not active; 400 currency mismatch | FR-ACC-06 |
| POST | `/api/accounts/{id}/withdraw` | AmountRequest | 200, AccountResponse | 401 missing/invalid token; 404 unknown account id or not owned by the caller; 400 non-positive amount; 409 account is not active; 409 insufficient funds; 400 currency mismatch | FR-ACC-07 |

**AccountResponse** (shared by all account endpoints):

```json
{
  "id": "uuid",
  "accountNumber": "10 digits",
  "type": "CHECKING",
  "status": "ACTIVE",
  "balance": 0,
  "currencyCode": "USD"
}
```

**AmountRequest** (deposit and withdraw):

| Field          | Type                | Notes                                  |
| -------------- | ------------------- | -------------------------------------- |
| `amount`       | string (BigDecimal) | required, > 0, max 4 decimal places    |
| `currencyCode` | string              | required, ISO 4217, must match account |


## Payments

Both accounts travel in the **body**, not the path — a transfer is a resource of
its own, not a sub-resource of either account.

| Method | Path | Request body | Success | Errors | FR |
| ------ | ---- | ------------ | ------- | ------ | -- |
| POST | `/api/payments/transfers` | TransferRequest | 201 + `Location`, TransferResponse | 401 missing/invalid token; 400 currency mismatch; 400 same account transfer; 400 missing an Idempotency-Key header; 400 non-positive amount; 404 unknown account or source account not owned by the caller; 409 concurrent modification; 409 insufficient funds; 409 non-active account; 422 same key, diff. body | FR-PAY-01 |
| GET | `/api/payments/transfers/{id}` | - | 200, TransferResponse | 401 missing/invalid token; 404 unknown transfer or caller owns neither account | FR-PAY-02 |

**Required header** on `POST /api/payments/transfers`:

| Header            | Notes                                                                                                                                          |
| ----------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- |
| `Idempotency-Key` | required, client-chosen, ≤ 64 chars; missing → 400. Keys are scoped per caller — the unique constraint is `(caller_id, idempotency_key)`. Same key replays the original 201 response; same key + different body → 422 (ADR-003) |

**TransferRequest**:

| Field           | Type                | Notes                                        |
| --------------- | ------------------- | -------------------------------------------- |
| `fromAccountId` | UUID                | required, must differ from `toAccountId`     |
| `toAccountId`   | UUID                | required                                     |
| `amount`        | string (BigDecimal) | required, > 0, max 4 decimal places          |
| `currencyCode`  | string              | required, ISO 4217, must match both accounts |

**TransferResponse** — `amount` serializes as a JSON **number**, matching
`AccountResponse.balance`. Money as a number is a precision hazard in a JS client
(it becomes a double); switching to strings is a project-wide call, not a
per-endpoint one — see [docs/12](12-open-questions.md).

```json
{
  "id": "uuid",
  "fromAccountId": "uuid",
  "toAccountId": "uuid",
  "amount": 25.0000,
  "currencyCode": "USD",
  "createdAt": "2026-08-20T10:15:30Z"
}
```

## AUTH

### POST /api/auth/register

Public. Creates a CUSTOMER and logs them in.

Request: `{ "email": "ann@example.com", "fullName": "Ann Lee", "password": "..." }`
Response 201: `{ "accessToken": "...", "refreshToken": "...", "tokenType": "Bearer", "expiresAt": "..." }`

No `Location` header — there is no `GET /api/users/{id}` to point at, and a
Location that 404s is worse than none (ADR-003 consequences).

| Status | When |
|---|---|
| 400 | missing/invalid field; password outside 8–72 |
| 409 | email already registered |


### POST /api/auth/login

Public. Exchanges credentials for a token pair.

Request: `{ "email": "ann@example.com", "password": "..." }`
Response 200: same `AuthResponse` shape as register.

Existing refresh tokens are NOT revoked — one session per device.

| Status | When |
|---|---|
| 400 | missing field, or an email that cannot be parsed |
| 401 | bad credentials — identical body for unknown email and wrong password |


### POST /api/auth/refresh

Public. Exchanges a refresh token for a new pair, and invalidates the one presented.

Request: `{ "refreshToken": "<opaque>" }`
Response 200: the same `AuthResponse` shape.

Single-use: the presented token cannot be used again. Presenting a token that has
already been used revokes every session that user has.

| Status | When |
|---|---|
| 400 | missing token |
| 401 | unknown, expired, or already-revoked — identical body in all three cases |

### POST /api/auth/logout

**Authenticated.** Authorization: Bearer <access token> required, like every non-public endpoint (NFR-11).

Request: `{ "refreshToken": "<opaque>" }`
Response 204: no body.

Revokes that one refresh token, if it exists and belongs to the caller. Other
devices are unaffected. The access token remains valid until it expires.

| Status | When |
|---|---|
| 204 | revoked, OR the token is unknown, already revoked, or someone else's |
| 400 | missing refreshToken |
| 401 | missing, malformed, expired or badly-signed access token |


## Fraud Detection

This slice adds **no write endpoints** — alerts are created by consuming
`PaymentCompleted` events, not by API calls. The single endpoint is
read-only, so alerts are observable (and the E2E test can assert on them):

| Method | Path | Request | Success | Errors | FR |
|---|---|---|---|---|---|
| GET | `/api/fraud-alerts?ownerId={uuid}` | - | 200, FraudAlertResponse[] | 400 missing or malformed ownerId | FR-FRAUD-01 |

**FraudAlertResponse**:

```json
{
  "id": "uuid",
  "paymentId": "uuid",
  "ownerId": "uuid",
  "amount": 12500.00,
  "reason": "LARGE_PAYMENT",
  "status": "RAISED",
  "createdAt": "2026-11-05T19:15:00Z"
}
```

## Notifications

This slice adds **no write endpoints** — notifications are created by consuming
`FraudAlertRaised` events, not by API calls. The single endpoint is
read-only and returns only the caller's own notifications — the recipient
is the JWT subject, so there is no user parameter to ask for anyone else's:

| Method | Path | Request | Success | Errors | FR |
|---|---|---|---|---|---|
| GET | `/api/notifications` | - | 200, NotificationResponse[] | 401 no token or invalid token | FR-NOT-02 |

**NotificationResponse**:

```json
{
  "id": "uuid",
  "alertId": "uuid",
  "accountId": "uuid",
  "type": "FRAUD_ALERT",
  "amount": 15000.00,
  "currencyCode": "USD",
  "status": "SENT",
  "createdAt": "2026-11-11T08:45:00Z"
}
```

## Reports

| Method | Path | Request body | Success | Errors | FR |
| ------ | ---- | ------------ | ------- | ------ | -- |
| GET | `/api/reports/statements?accountId={id}&month=YYYY-MM` | - | 200, StatementResponse | 400 invalid month; 401 unauthenticated; 404 unknown account, or account belongs to another customer | FR-REP-01 |
| GET | `/api/reports/transactions?accountId={id}&from={date}&to={date}` | - | 200, TransactionEntryResponse[] | 400 invalid date or from after to; 401 unauthenticated; 404 unknown account, or account belongs to another customer | FR-REP-02 |

**StatementResponse**:
```
{
  "accountId": "uuid",
  "month": "2026-11",
  "openingBalance": 0,
  "closingBalance": 0,
  "totalIn": 0,
  "totalOut": 0,
  "currencyCode": "USD",
  "transactions": [ TransactionEntryResponse ]
}
```

**TransactionEntryResponse**:
```
{
  "id": "uuid",
  "type": "DEPOSIT" | "WITHDRAWAL" | "TRANSFER_IN" | "TRANSFER_OUT",
  "amount": 0,
  "currencyCode": "USD",
  "counterpartyAccountId": "uuid or null",
  "occurredAt": "instant"
}
```
