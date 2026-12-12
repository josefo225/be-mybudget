# mybudget — notes for the frontend

Decisions and hints from the backend that the frontend project (React + TypeScript + Capacitor)
must take into account. This file is the starting point for that project; keep it updated
as backend features are built.

## API basics

- Base URL: `http://localhost:8082/api/v1/...` (local). Endpoints are listed in
  [Endpoints](#endpoints) as features are built; Swagger UI is at
  `http://localhost:8082/swagger-ui.html` (OpenAPI JSON at `/v3/api-docs`).
- CORS allows: `http://localhost:5173` (Vite dev server), `capacitor://localhost`,
  `https://localhost`, `http://localhost`.
- **No authentication yet.** The backend uses one hardcoded user. Login (JWT + rotating
  refresh token) will come with the future `auth-server`; plan for adding an
  `Authorization` header later.
- JSON field names are camelCase (e.g. `exchangeRate`, `createdAt`).
- **Errors** follow RFC 9457 Problem Details (`application/problem+json`) with a `code` to
  translate: see [Error codes and translation](#error-codes-and-translation). Statuses:
  - `400` — invalid request (invalid body with field `errors`, unknown `sort`, malformed JSON).
  - `404` — not found (also when the resource belongs to another user).
  - `409` — conflict: someone else changed the data (see *Updates*), or the request
    conflicts with existing data. Reload and let the user retry.
  - `422` — business rule broken (e.g. a duplicate name).
  - `500` — unexpected server error.
- **Pagination** uses Spring `Pageable`: query params `page` (from 0), `size` (default 20,
  max 100) and `sort` (e.g. `sort=date,desc`).
- **Name search:** every list accepts an optional `name` filter that matches part of the
  name, ignoring case and accents (`habitacion` finds `Habitación`). Blank = no filter.

## Error codes and translation

The backend only writes English. **The frontend translates every message shown to the user**,
using the `code` of the error (never by parsing the English text):

```json
{ "status": 422, "title": "Unprocessable Content", "detail": "Unknown currency: EUR",
  "code": "currency.unknown", "args": { "currencyCode": "EUR" } }
```

- `code` — stable key to look up in the frontend's language files.
- `args` — values to insert in the translated message (only when the message has them).
- `detail` — English text; use it only as a fallback for a code the frontend doesn't know
  yet (and log that code).

Validation errors (`request.validation`) list each invalid field with the rule that failed
and its limits, to show next to the field:

```json
{ "status": 400, "code": "request.validation",
  "errors": {
    "name":         { "code": "NotBlank", "message": "must not be blank" },
    "currencyCode": { "code": "Size", "message": "size must be between 3 and 3",
                      "args": { "min": 3, "max": 3 } } } }
```

**Error codes**

| Code | Status | `args` | Meaning |
|---|---|---|---|
| `request.validation` | 400 | — | Invalid body; see `errors` |
| `request.invalidSort` | 400 | `property` | Unknown `sort` property |
| `request.invalid` | 4xx | — | Any other invalid request (malformed JSON, unknown enum value, wrong parameter type, method not allowed, unknown path) |
| `account.notFound` | 404 | `id` | Account doesn't exist or belongs to another user |
| `currency.unknown` | 422 | `currencyCode` | Unknown currency code |
| `conflict.version` | 409 | — | Changed by someone else; reload and retry |
| `conflict.data` | 409 | — | Conflicts with existing data; reload and retry |
| `server.error` | 500 | — | Unexpected error |

Not-found codes always follow `<resource>.notFound` with `args.id`.

**Field rule codes** (in `errors`)

| Code | `args` | Meaning |
|---|---|---|
| `NotBlank` | — | Required text, can't be empty |
| `NotNull` | — | Required value |
| `Size` | `min`, `max` | Text length between `min` and `max` |

**What is never translated:** user data (account, category and budget names, descriptions,
bank names). Currency names can be shown in the user's language with
`Intl.DisplayNames(locale, { type: 'currency' }).of(code)`; the `name` from the API is the
English fallback. Formatting amounts and dates for the user's locale is display, not
calculation (allowed).

## Creating and updating

- **Idempotency:** creating a transaction or a transfer requires an `Idempotency-Key` header
  with a UUID (`crypto.randomUUID()`). Generate it **once per user action** and send the same
  key on every retry of that action; a new action gets a new key. A retry with the same key
  returns the already-created transaction instead of a duplicate.
- **Updates (optimistic locking):** editable resources have a `version` number. Send back
  the `version` you loaded. If the API answers `409`, the data changed elsewhere: reload it
  and let the user retry.

## The frontend doesn't calculate

**The frontend only displays and sends data; every calculation is done by the backend**
(balances, totals, sums, budget progress, conversions, etc.). If a screen needs a computed
value, the backend provides it. A calculation in the frontend is only allowed when strictly
necessary and approved by the project owner.

## Money and dates

- Money is sent and received as **strings** in plain notation (`"1000.5000"`), never JSON
  numbers, so it is never turned into a floating-point number. Show it as it comes (format
  it for display only); send amounts in requests as strings too (`"amount": "150.25"`).
- Each currency has a `symbol` (e.g. `₡`, `$`) to show next to amounts. Several currencies
  can share a symbol (USD and MXN are both `$`), so show the code where it could be ambiguous.
- Each transaction amount is in its account's currency, plus the `exchangeRate` to the
  user's base currency. The base currency is a user setting (default `USD`).
- Available currencies come from `GET /currencies` (never hardcode the list).
- A transaction's `date` is date-only (`YYYY-MM-DD`), no time and no time zone: don't convert
  it with `new Date()` (it shifts days by time zone). Timestamps (`createdAt`, `updatedAt`)
  are UTC.

## Domain rules that affect the UI

- **Accounts:** types `BANK`, `CREDIT_CARD`, `CASH`. `bank` is optional (cash has none);
  a blank `bank` is saved as `null`.
  Accounts are closed with `active = false`, not deleted.
- **Transactions:** `amount` is **always positive**; `type` is `INFLOW` (money in) or `OUTFLOW`
  (money out). The UI decides signs and colors.
- **Statuses:** `INITIAL` (account's initial balance), `PROJECTED` (planned), `PENDING`
  (happened, not yet in the bank), `RECONCILED` (confirmed with the bank statement).
  `RECONCILED` transactions can't be deleted.
- **Balance:** each account has one `balance`, computed by the backend (never by the
  client). By default it includes all statuses; `includeProjected=false` leaves out
  `PROJECTED` transactions (the money you actually have now).
- **Credit cards:** the balance goes negative when there is debt; show it as "owed". A card
  purchase is an expense. Paying the card is a **transfer** (bank → card), not an expense.
- **Transfers:** made of two linked transactions (an `OUTFLOW` and an `INFLOW`), each pointing
  to the other. Show them as one transfer, and exclude them from expense/income totals.
- **Categories:** parent/child hierarchy. A category has no income/expense kind: any category
  can be used for both `INFLOW` and `OUTFLOW`. Deactivated with `active = false`.
- **Budgets:** a user can have several, each with a unique name, a period (`WEEKLY`,
  `MONTHLY`, `YEARLY`) and a planned amount per category. The start date is **not stored**:
  the user picks it when checking the budget, and the backend shows each category as under,
  at or over budget. Deleting is a soft delete (`active = false`); the name of a deleted
  budget stays taken.
- **Recurring transactions:** rules (`DAILY`, `WEEKLY`, `MONTHLY`, `YEARLY`) that create
  `PROJECTED` transactions. The rule has no exchange rate: the UI must ask for it when a
  transaction from the rule is saved.

## Endpoints

Paged lists return `{ "content": [...], "page": { "size", "number", "totalElements", "totalPages" } }`.

### Currencies

- `GET /currencies` → `[{ "code": "USD", "name": "US dollar", "symbol": "$" }]`, sorted by
  code. Use it to pick the currency when creating an account. Other responses embed the same
  `{ code, name, symbol }` object.

### Accounts

Response (`AccountResponse`):

```json
{ "id": 1, "name": "Savings",
  "currency": { "code": "CRC", "name": "Costa Rican colón", "symbol": "₡" },
  "accountType": "BANK", "bank": "Bank A", "active": true, "version": 0,
  "balance": "500.0000" }
```

| Method | Path | Body | Notes |
|---|---|---|---|
| `GET` | `/accounts` | — | Paged, sorted by `name` by default. Optional `active=true/false` filter (none = all), `name` search and `includeProjected` (default `true`). |
| `GET` | `/accounts/{id}` | — | Optional `includeProjected` (default `true`). |
| `POST` | `/accounts` | `{ name, currencyCode, accountType, bank? }` | `201`. New accounts are active with balance 0. Unknown currency → `422`. |
| `PUT` | `/accounts/{id}` | `{ name, accountType, bank?, version }` | Edits the details. The currency can't change. Send all fields. |
| `PATCH` | `/accounts/{id}/active` | `{ active, version }` | Closes (`false`) or reopens (`true`) the account. |

There is no delete: accounts are closed. The initial balance of an account will be added as
an `INITIAL` transaction (Transactions feature).
