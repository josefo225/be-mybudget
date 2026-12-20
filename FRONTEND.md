# mybudget — notes for the frontend

Decisions and hints from the backend that the frontend project (React + TypeScript + Capacitor)
must take into account. This file is the starting point for that project; keep it updated
as backend features are built.

## API basics

- Base URL: `http://localhost:8082/api/v1/...` (local). Endpoints are listed in
  [Endpoints](#endpoints) as features are built; Swagger UI is at
  `http://localhost:8082/swagger-ui.html` (OpenAPI JSON at `/v3/api-docs`), only when the
  backend runs locally (`bootRun`): production doesn't publish them.
- CORS allows: `http://localhost:5173` (Vite dev server), `capacitor://localhost`,
  `https://localhost`, `http://localhost`.
- **Login:** every endpoint needs `Authorization: Bearer <access token>`, with a token from
  **gatekeeper**, a separate identity service (`http://localhost:8081` locally) shared by several
  apps. Its `INTEGRATION.md` is the full guide (*Login flow*, *React setup* with
  `oidc-client-ts`, *OAuth2 errors in apps*). For mybudget:
  - The app never shows its own login form: it sends the user to gatekeeper's login page
    (authorization code + PKCE). The user signs up there too.
  - Client id `mybudget-web`, scopes `openid profile email`; locally the redirect URI is
    `http://localhost:5173/callback` and the post-logout one `http://localhost:5173/`, exactly.
    The mobile app (Capacitor) will have its own client; gatekeeper doesn't support it yet.
  - Send the **access token**, never the ID token. The user's name and email come from the ID
    token: mybudget doesn't have them.
  - A new user has no access to mybudget until an admin grants it; gatekeeper shows a
    "waiting for access" page meanwhile.
  - `401 auth.unauthenticated`: the token is missing, invalid or expired (they last 10 minutes).
    Refresh it once and retry; if that fails, start the login again.
  - `403 auth.forbidden`: a valid token without the `USER` role. Show "no access"; don't send
    the user to log in again, it would loop.
  - After the first login with access, if `GET /configuration` has no `baseCurrency`, ask
    for it before anything else (see [Configuration](#configuration)).
- JSON field names are camelCase (e.g. `exchangeRate`, `createdAt`).
- **Errors** follow RFC 9457 Problem Details (`application/problem+json`) with a `code` to
  translate: see [Error codes and translation](#error-codes-and-translation). Statuses:
  - `400` — invalid request (invalid body with field `errors`, unknown `sort`, malformed JSON).
  - `401` — no valid access token. `403` — the user doesn't have the needed role (see *Login*).
  - `404` — not found (also when the resource belongs to another user).
  - `409` — conflict: someone else changed the data (see *Updates*), or the request
    conflicts with existing data. Reload and let the user retry.
  - `422` — business rule broken (e.g. a duplicate name).
  - `500` — unexpected server error.
- **Pagination** uses Spring `Pageable`: query params `page` (from 0), `size` (default 20,
  max 100) and `sort` (e.g. `sort=date,desc`).
- **Name search:** every paged list and the category tree accept an optional `name` filter
  that matches part of the name, ignoring case and accents (`habitacion` finds `Habitación`).
  `%`, `_` and `\` are normal characters, not wildcards: send what the user typed (URL encoded).
  Blank = no filter. The short fixed lists (`/currencies`, `/configuration`) have none.
- **Request id:** every response has an `X-Request-Id` header (exposed to the browser by
  CORS), and every error body has the same value as `requestId`. The client may send its
  own `X-Request-Id` (e.g. a UUID per request, up to 64 characters of `A-Z a-z 0-9 . _ -`);
  any other value is replaced by one the server generates. Log it with every error and show
  it in error screens or bug reports ("Error id: …"), so a problem can be found in the
  server logs.

## Error codes and translation

The backend only writes English. **The frontend translates every message shown to the user**,
using the `code` of the error (never by parsing the English text):

```json
{ "status": 422, "title": "Unprocessable Content", "detail": "Unknown currency: EUR",
  "code": "currency.unknown", "args": { "currencyCode": "EUR" },
  "requestId": "3f1c2a9e-7b4d-4c1e-9a2f-5d6e8b0c1a23" }
```

- `code` — stable key to look up in the frontend's language files.
- `args` — values to insert in the translated message (only when the message has them).
- `detail` — English text; use it only as a fallback for a code the frontend doesn't know
  yet (and log that code).
- `requestId` — the request's id, also in the `X-Request-Id` header (see *API basics*).
  Not translated; show it as a reference for support.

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
| `auth.unauthenticated` | 401 | — | The access token is missing, invalid, expired or for another app; refresh it or log in |
| `auth.forbidden` | 403 | — | The user's token doesn't have the `USER` role in mybudget |
| `account.notFound` | 404 | `id` | Account doesn't exist or belongs to another user |
| `currency.unknown` | 422 | `currencyCode` | Unknown currency code |
| `category.notFound` | 404 | `id` | Category doesn't exist or belongs to another user |
| `category.parentUnknown` | 422 | `parentId` | The parent category doesn't exist or belongs to another user |
| `category.parentInactive` | 422 | `parentId` | The parent category is closed (on create, move or reopen) |
| `category.parentCycle` | 422 | `parentId` | A category can't be moved under itself or one of its descendants |
| `category.nameTaken` | 422 | `name` | Another category at the same level already has this name (closed ones too) |
| `category.maxDepth` | 422 | `maxDepth` | The category (with its descendants, when moving) would go deeper than `maxDepth` levels |
| `configuration.unknown` | 422 | `name` | Unknown setting name |
| `configuration.alreadySet` | 422 | `name` | The setting is already set and can't be changed (e.g. the base currency) |
| `configuration.baseCurrencyMissing` | 422 | — | The user hasn't set the base currency yet (signup not finished); ask for it |
| `conflict.version` | 409 | — | Changed by someone else; reload and retry |
| `conflict.data` | 409 | — | Conflicts with existing data; reload and retry |
| `server.error` | 500 | — | Unexpected error (also when the backend can't reach gatekeeper to check a token) |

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
  user's base currency. The base currency is a user setting with **no default**: see
  [Configuration](#configuration).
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
- **Categories:** a tree of **at most 4 levels** by default (a server setting; the
  `422 category.maxDepth` error carries the real limit in `args.maxDepth`). A category
  without `parentId` is a root, level 1. A category has no income/expense kind: any category
  can be used for both `INFLOW` and `OUTFLOW`.
  - Don't offer "add child" on a category at the last level (level 4 by default). When
    moving, the whole subtree must fit: a category with children can't go as deep as a leaf
    (`422 category.maxDepth`).
  - Names are unique among siblings (the same name is fine under different parents); a closed
    category keeps its name taken.
  - A category can be moved by changing its `parentId` (its descendants move with it), but
    not under itself or one of its descendants. A new or moved category needs an open parent.
  - Closing (`active = false`) closes the category **and all its descendants**; reopening
    reopens only that category, and only if its parent is open. Warn the user before closing
    a category with children, and reload the tree afterwards.
  - Pickers (e.g. for a transaction) should use `GET /categories?active=true`.
- **Budgets:** a user can have several, each with a unique name, a period (`WEEKLY`,
  `MONTHLY`, `YEARLY`) and a planned amount per category. The start date is **not stored**:
  the user picks it when checking the budget, and the backend shows each category as under,
  at or over budget. Deleting is a soft delete (`active = false`); the name of a deleted
  budget stays taken.
- **Recurring transactions:** rules (`DAILY`, `WEEKLY`, `MONTHLY`, `YEARLY`) that create
  `PROJECTED` transactions. The rule has no exchange rate: when a transaction from the rule
  is saved, the UI asks for it only if the account's currency differs from the base currency
  (otherwise the backend sets it to 1).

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

### Categories

`GET /categories` returns the **whole tree, not paged**: the root categories, each with its
`children` nested at any depth, every level sorted by name. Draw it as it comes.

```json
[ { "id": 1, "name": "Food", "description": null, "parentId": null, "active": true, "version": 0,
    "children": [
      { "id": 2, "name": "Groceries", "description": "Weekly shopping", "parentId": 1,
        "active": true, "version": 0, "children": [] } ] } ]
```

The other endpoints return a single category (`CategoryResponse`), without `children`:

```json
{ "id": 2, "name": "Groceries", "description": "Weekly shopping", "parentId": 1,
  "active": true, "version": 0 }
```

| Method | Path | Body | Notes |
|---|---|---|---|
| `GET` | `/categories` | — | The tree. Optional filters `active=true/false` (none = all) and `name` (part of the name, ignoring case and accents). The filters choose the matching categories, and each match comes **with all its ancestors** so it keeps its path: `name=room` on `Home > Furniture > Room` returns that whole path. Children of a match are only included if they match too. |
| `GET` | `/categories/{id}` | — | |
| `POST` | `/categories` | `{ name, description?, parentId? }` | `201`. No `parentId` = root. New categories are open. `422`: `category.parentUnknown`, `category.parentInactive`, `category.maxDepth`, `category.nameTaken`. |
| `PUT` | `/categories/{id}` | `{ name, description?, parentId?, version }` | Edits and/or moves. Send all fields: a missing `parentId` makes it a root. The name must be free at the new level. `422`: the create codes plus `category.parentCycle`. |
| `PATCH` | `/categories/{id}/active` | `{ active, version }` | Closes (`false`, with all descendants) or reopens (`true`, only this one; `422 category.parentInactive` if its parent is closed). |

There is no delete: categories are closed. `name` max 120 characters, `description` max 255
(blank is saved as `null`).

### Configuration

The user's settings, as `{ name, value, description, version }` with `value` as text and an
optional `description` written by the user (`null` when not given). Known names:

- `baseCurrency` — ISO 4217 code of the user's base currency (pick it from `GET /currencies`).
  **No default.** It is set once, as part of signup: if `GET /configuration` has no
  `baseCurrency`, ask for it before anything else and `POST` it. It **can't be changed** yet
  (`422 configuration.alreadySet`); a future feature will allow it. Endpoints that need it
  (transactions, budgets) answer `422 configuration.baseCurrencyMissing` while it is missing.

| Method | Path | Body | Notes |
|---|---|---|---|
| `GET` | `/configuration` | — | The user's stored settings, sorted by name: a plain array, **not paged**. `[]` = signup not finished. |
| `POST` | `/configuration` | `{ name, value, description? }` | `201`. Sets a setting once. `422`: `configuration.unknown`, `configuration.alreadySet`, `currency.unknown`. `name` max 100 characters, `value` max 500, `description` max 255 (blank is saved as `null`). |

```json
[ { "name": "baseCurrency", "value": "USD", "description": "Main currency", "version": 0 } ]
```
