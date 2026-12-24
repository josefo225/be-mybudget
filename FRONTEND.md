# mybudget — notes for the frontend

Decisions and hints from the backend that the frontend project (React + TypeScript + Capacitor)
must take into account. This file is the starting point for that project; keep it updated
as backend features are built.

## Before starting

- **Read also** gatekeeper's `INTEGRATION.md` (in its backend project): the login guide, with the
  React setup.
- **Run the backend with only Docker:** `docker compose up -d --build` in gatekeeper's backend
  project, then in this one. The API answers on `http://localhost:8082`. Run the web app on
  exactly `http://localhost:5173` (Vite: `strictPort: true`): login and CORS only accept that
  address.
- **First login:** sign up on gatekeeper's page, then its admin grants the user access to
  `mybudget` with the role `USER`.

**Suggestions**

- **Build order:** login and base currency, accounts, categories, transactions, transfers,
  settings. Web first; the mobile app (Capacitor) waits until gatekeeper supports its login.
- **Generate the TypeScript types** from the API instead of writing them by hand, e.g. with
  `npx openapi-typescript http://localhost:8082/v3/api-docs -o src/api/schema.d.ts`, and again
  when the backend changes.
- **One shared API client** for what every call needs: the access token, one refresh and retry on
  a `401`, the `Idempotency-Key`, and turning an error's `code` and `args` into a translated
  message.

**First screen:** a table of the user's accounts with their current balance:
`GET /accounts?active=true&includeProjected=false`. `balance` is then the money there is now,
without planned (`PROJECTED`) transactions, in each account's own currency. The list is paged
(`size` up to 100).

**Home page:** the accounts in groups, by bank or by currency, each with its totals:
`GET /accounts/groups?by=BANK&active=true&includeProjected=false` (see [Accounts](#accounts)).

**Not available yet** (don't build screens for these, and don't calculate them in the frontend):

- A total across all accounts, or income totals by period or category (expenses by category are in
  [Reports](#reports)).
- Changing the base currency.

## API basics

- Base URL: `http://localhost:8082/api/v1/...` (local). Endpoints are listed in
  [Endpoints](#endpoints) as features are built; Swagger UI is at
  `http://localhost:8082/swagger-ui.html` (OpenAPI JSON at `/v3/api-docs`), only when the
  backend runs locally (`bootRun` or Docker): production doesn't publish them.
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
| `account.unknown` | 422 | `accountId` | The account sent in the body doesn't exist or belongs to another user |
| `account.inactive` | 422 | `accountId` | The account is closed: its transactions can't be created, edited or deleted until it is reopened |
| `transaction.notFound` | 404 | `id` | Transaction doesn't exist or belongs to another user |
| `transaction.initialExists` | 422 | `accountId` | The account already has an initial balance |
| `transaction.initialCategory` | 422 | — | An initial balance can't have a category |
| `transaction.initialStatusFixed` | 422 | — | A transaction can't change to or from `INITIAL` |
| `transaction.repeated` | 422 | `id` | The transaction is more than once in the bulk status change |
| `transaction.reconciled` | 422 | — | A reconciled transaction can't be edited or deleted; change its status first |
| `transaction.partOfTransfer` | 422 | — | Edit or delete the transfer, not one of its transactions |
| `transfer.notFound` | 404 | `id` | Transfer doesn't exist, belongs to another user, or the id is a normal transaction |
| `transfer.sameAccount` | 422 | — | The two accounts must be different |
| `transfer.initialStatus` | 422 | — | A transfer can't have the status `INITIAL` |
| `transfer.amountsDiffer` | 422 | `currencyCode` | Both accounts have the same currency, so the amounts must be equal |
| `transfer.rateMismatch` | 422 | — | The rate sent doesn't match the amounts |
| `transfer.rateOutOfRange` | 422 | — | The amounts are too far apart to calculate an exchange rate |
| `transaction.exchangeRateRequired` | 422 | `currencyCode` | The account isn't in the base currency, so the exchange rate is needed |
| `currency.unknown` | 422 | `currencyCode` | Unknown currency code |
| `category.notFound` | 404 | `id` | Category doesn't exist or belongs to another user |
| `category.unknown` | 422 | `categoryId` | The category sent in the body doesn't exist or belongs to another user |
| `category.inactive` | 422 | `categoryId` | The category is closed |
| `category.parentUnknown` | 422 | `parentId` | The parent category doesn't exist or belongs to another user |
| `category.parentInactive` | 422 | `parentId` | The parent category is closed (on create, move or reopen) |
| `category.parentCycle` | 422 | `parentId` | A category can't be moved under itself or one of its descendants |
| `category.nameTaken` | 422 | `name` | Another category at the same level already has this name (closed ones too) |
| `category.maxDepth` | 422 | `maxDepth` | The category (with its descendants, when moving) would go deeper than `maxDepth` levels |
| `budget.notFound` | 404 | `id` | Budget doesn't exist or belongs to another user |
| `budget.nameTaken` | 422 | `name` | Another budget already has this name (closed ones too) |
| `budget.categoryRepeated` | 422 | `categoryId` | The category is more than once in the budget |
| `budget.categoryOverlap` | 422 | `categoryId`, `ancestorId` | The budget has a category together with one of its ancestors, which already covers it |
| `budget.exchangeRateRequired` | 422 | `categoryId`, `currencyCode` | The category is planned in another currency than the base one, so the exchange rate is needed |
| `recurringTransaction.notFound` | 404 | `id` | Recurring transaction doesn't exist or belongs to another user |
| `recurringTransaction.endBeforeStart` | 422 | — | The end date can't be before the start date |
| `recurringTransaction.inactive` | 422 | — | The rule is closed: reopen it to save or skip |
| `recurringTransaction.finished` | 422 | — | The rule is past its end date: there is nothing to save or skip |
| `import.invalidFile` | 422 | — | The file isn't of the chosen format, or it is damaged |
| `import.invalidRow` | 422 | `line`, `column` | The file has a wrong value in that line and column (the column's name in the file). For `category`: no open category has that path |
| `import.empty` | 422 | — | The file has no transactions |
| `import.currencyMismatch` | 422 | `fileCurrency`, `accountCurrency` | The file is from an account in another currency |
| `import.matchInvalid` | 422 | `transactionId` | The transaction can't be that row (it changed, it doesn't exist or two rows use it): load the preview again |
| `configuration.unknown` | 422 | `name` | Unknown setting name |
| `configuration.notFound` | 404 | `id` (the name) | The setting isn't set yet: create it with `POST` |
| `configuration.alreadySet` | 422 | `name` | The setting is already set. Change it with `PUT`, except the base currency, which can't be changed |
| `configuration.invalidValue` | 422 | `name`, `min`, `max` | The value must be a whole number between `min` and `max` |
| `configuration.baseCurrencyMissing` | 422 | — | The user hasn't set the base currency yet (signup not finished); ask for it |
| `conflict.version` | 409 | `id` (when known) | Changed by someone else; reload and retry. `id` is the resource that changed: in a bulk change, the first one found |
| `conflict.data` | 409 | — | Conflicts with existing data; reload and retry |
| `server.error` | 500 | — | Unexpected error (also when the backend can't reach gatekeeper to check a token) |

Not-found codes always follow `<resource>.notFound` with `args.id`.

**Field rule codes** (in `errors`)

| Code | `args` | Meaning |
|---|---|---|
| `NotBlank` | — | Required text, can't be empty |
| `NotNull` | — | Required value |
| `NotEmpty` | — | The list needs at least one element |
| `Size` | `min`, `max` | Text length, or number of elements of a list, between `min` and `max` |
| `Positive` | — | Must be greater than 0 |
| `Digits` | `integer`, `fraction` | At most `integer` digits before the decimal point and `fraction` after it |

In a list, the field name has the position (from 0): `"categories[1].amount"`.

**What is never translated:** user data (account, category and budget names, descriptions,
bank names). Currency names can be shown in the user's language with
`Intl.DisplayNames(locale, { type: 'currency' }).of(code)`; the `name` from the API is the
English fallback. Formatting amounts and dates for the user's locale is display, not
calculation (allowed).

## Creating and updating

- **Idempotency:** creating a transaction (also from a recurring one) or a transfer requires an `Idempotency-Key` header
  with a UUID (`crypto.randomUUID()`). Generate it **once per user action** and send the same
  key on every retry of that action; a new action gets a new key. A retry with the same key
  returns the already-created transaction (also `201`) instead of a duplicate. A missing key or
  one that isn't a UUID is a `400`. If a retry arrives while the first request is still running,
  it can get `409 conflict.data`: retry again with the **same** key.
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
- **Decimals:** the backend already rounds to the user's settings `amountDecimals` and
  `rateDecimals` (see [Configuration](#configuration)); don't round again. They are only for
  display: the user can type up to 4 decimals in an amount and 6 in a rate, whatever the
  settings, and they are stored as sent.
- **Edit forms:** load the resource with its own `GET /{id}`, never from a list row. Lists are
  rounded; the single resource has the exact numbers, so saving it loses nothing.
- Each currency has a `symbol` (e.g. `₡`, `$`) to show next to amounts. Several currencies
  can share a symbol (USD and MXN are both `$`), so show the code where it could be ambiguous.
- Each transaction amount is in its account's currency, plus the `exchangeRate` to the
  user's base currency. The base currency is a user setting with **no default**: see
  [Configuration](#configuration).
- **Formatting:** give `Intl.NumberFormat` the string itself, never `Number(amount)` (it loses
  digits in big amounts), and as many decimals as the string has: the `currency` style shows 2 by
  default and would round again.

  ```ts
  const decimals = amount.split('.')[1]?.length ?? 0;
  new Intl.NumberFormat(locale, { style: 'currency', currency: code,
    minimumFractionDigits: decimals, maximumFractionDigits: decimals })
    .format(amount as Intl.StringNumericLiteral);
  ```
- Available currencies come from `GET /currencies` (never hardcode the list). Today: CRC, MXN and
  USD.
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
  `INITIAL`: one per account, without a category, and its status never changes.
  `RECONCILED` transactions can't be edited or deleted: offer "change back to pending" first.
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
- **Budgets:** a user can have several, each with a unique name, a period (`WEEKLY`, `MONTHLY`,
  `YEARLY`) and a planned amount per category, to receive (`INFLOW`, e.g. the salary) or to spend
  (`OUTFLOW`), each in its **own currency** with an exchange rate the user writes; it is compared and
  added in the base currency. The start date is
  **not stored**: the user picks it when checking the budget, and the backend shows each category
  as under, at or over budget. Budgets are closed with `active = false`, not deleted; a closed
  budget keeps its name taken.
  - **A category covers everything under it**, so a budget can't have a category together with one
    of its ancestors or descendants. In the picker, once a category is chosen, disable its
    ancestors and descendants (siblings are fine). Different budgets don't affect each other.
  - The children of a category can be planned in different currencies: budget them instead of the parent.
  - When only the children are budgeted, what is recorded directly in the parent isn't in the budget.
- **Recurring transactions:** rules (`DAILY`, `WEEKLY`, `MONTHLY`, `YEARLY`) to create `PROJECTED`
  transactions, e.g. the rent. **Nothing is created automatically:** show the rules that are due,
  and the user saves or skips each one. A rule is never a transfer.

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

There is no delete: accounts are closed, and a closed account's transactions are read-only. The
initial balance is an `INITIAL` transaction (see [Transactions](#transactions)). `balance` is
rounded to `amountDecimals`. `name` and `bank` max 120 characters. Account names can repeat.

#### Account groups (home page)

`GET /accounts/groups?by=BANK|CURRENCY`: every account (not paged), in groups. `by` is required
(missing or unknown → `400 request.invalid`). Optional `active` and `includeProjected` filters,
as in `GET /accounts`.

```json
[
  { "bank": "BAC", "currency": null, "total": null,
    "baseTotal": "1071157.3750", "baseTotalIncomplete": false,
    "rates": [{ "currencyCode": "USD", "rate": "510.250000" }],
    "accounts": [
      { "id": 1, "name": "Checking", "currency": { "code": "CRC", "name": "Costa Rican colón", "symbol": "₡" },
        "accountType": "BANK", "bank": "BAC", "active": true, "version": 3,
        "balance": "1250000.0000", "baseBalance": "1250000.0000" },
      { "id": 2, "name": "Visa", "currency": { "code": "USD", "name": "US dollar", "symbol": "$" },
        "accountType": "CREDIT_CARD", "bank": "BAC", "active": true, "version": 1,
        "balance": "-350.5000", "baseBalance": "-178842.6250" }
    ] },
  { "bank": null, "currency": null, "total": null, "baseTotal": "45000.0000",
    "baseTotalIncomplete": false, "rates": [], "accounts": [ ... ] }
]
```

- **By bank:** `bank` is set and `total` is `null` (a bank's accounts can have several
  currencies); only `baseTotal`. The accounts without a bank come last with `bank: null`: show
  them as "No bank" (translated).
- **By currency:** `currency` is set (`bank` is `null`); `total` is the plain sum in that
  currency, and `baseTotal` the same in the base currency.
- **Base amounts are approximate:** balances stay in each account's currency. `baseBalance` is
  `balance` × the **newest rate the user recorded for that currency** (the latest transaction's
  `exchangeRate`, leaving out `PROJECTED` ones and transfers with rate `0`). The base currency
  uses 1. `rates` lists the rates a group used (not the base currency): show them next to the
  base total, e.g. "≈ ₡1,071,157 (USD at 510.25)".
- **No rate yet** (a currency with no transaction that has a rate): its accounts have
  `baseBalance: null`, the group's `baseTotal` leaves them out and `baseTotalIncomplete` is
  `true` (`baseTotal` is `null` if no account in the group could be converted). Mark the total
  as incomplete; never show it as exact. A zero balance needs no rate.
- Groups are sorted by bank name (ignoring case) or currency code; accounts by name. Bank names
  are grouped exactly as typed ("BAC" and "bac" are two groups). Amounts are rounded to
  `amountDecimals`, rates to `rateDecimals`.

### Transactions

Response (`TransactionResponse`):

```json
{ "id": 7, "date": "2026-12-20",
  "account": { "id": 1, "name": "Card",
               "currency": { "code": "CRC", "name": "Costa Rican colón", "symbol": "₡" } },
  "description": "Lunch", "type": "OUTFLOW",
  "amount": "2500.5000", "exchangeRate": "0.001950", "baseAmount": "4.88",
  "category": { "id": 5, "name": "Food" }, "status": "PENDING",
  "bankDate": null, "bankReference": null, "bankDescription": null,
  "transferTransactionId": null, "version": 0 }
```

`baseAmount` is `amount × exchangeRate` in the user's base currency, always rounded to
`amountDecimals`. `category` is `null` when not categorized.
`transferTransactionId` is the other transaction of a transfer, or `null` for a normal one: when
it has a value, edit and delete through [Transfers](#transfers).

| Method | Path | Body | Notes |
|---|---|---|---|
| `GET` | `/transactions` | — | Paged, newest date first. Optional filters, all combined: `accountId`, `categoryId` (with its subcategories), `uncategorized=true` (only those that still need a category; initial balances and transfers are left out, since they never have one), `includeInitial=true` (also the `INITIAL` transactions, which are left out by default; only together with `accountId`, ignored without it), `type`, `status`, `dateFrom` and `dateTo` (`YYYY-MM-DD`, both included), `description` (part of the description, the bank description or the bank reference, like the name search). Amounts and rates are rounded. |
| `GET` | `/transactions/{id}` | — | Exact `amount` and `exchangeRate`: use it for the edit form. |
| `POST` | `/transactions` | `{ accountId, date, description, type, amount, exchangeRate?, categoryId?, status, bankDate?, bankReference?, bankDescription? }` | `201`. Needs the `Idempotency-Key` header. |
| `PUT` | `/transactions/{id}` | `{ date, description, type, amount, exchangeRate?, categoryId?, bankDate?, bankReference?, bankDescription?, version }` | Send all fields: a missing optional field is cleared. The account can't change (delete and create again); the status has its own endpoint. |
| `PATCH` | `/transactions/{id}/status` | `{ status, version }` | Changes the status, also from `RECONCILED` back to `PENDING`. |
| `PATCH` | `/transactions/status` | `{ status, transactions: [{ id, version }] }` | Changes the status of 1 to 100 transactions, **all or none**. Returns an array of `TransactionResponse`. See *Bulk status change*. |
| `DELETE` | `/transactions/{id}` | — | `204`. **Permanent**: ask the user to confirm. |

- **Exchange rate:** show the field, as required, only when the account's currency isn't the base
  currency. Otherwise don't send it: the backend uses 1 and ignores any value.
- **Initial balance:** a `POST` with status `INITIAL` and no category. Money in the account is an
  `INFLOW`; a card's debt is an `OUTFLOW`. The list hides it by default: only the account
  detail shows it, with `accountId` and `includeInitial=true` (without `accountId` the flag is
  ignored). It still counts in the balance, and `GET /transactions/{id}` returns it.
- **Bulk status change:** one target status for all, with the same rules as the single change for each
  one (never to or from `INITIAL`, not in a closed account, each side of a transfer on its own). If
  one fails, none change, and the error is about the first one that fails.
  - The answer has **every** transaction sent, in the same order, with its current version and exact
    numbers (not rounded as in the list).
  - One already in the target status is left as it is, with no error, even if its version is old. So
    a retry after a lost answer is safe: send the same body again, without an `Idempotency-Key`.
  - Errors: `409 conflict.version` and `404 transaction.notFound` with `args.id`; `422
    transaction.repeated` with `args.id` when an id is sent twice; `400 request.validation` with
    `Size` on `transactions` when the list is empty or has more than 100.
- **Category:** offer only open ones. A transaction keeps a category that was closed later, so
  show it in the edit form even if it isn't in the picker.
- `description` max 255 characters, `bankReference` 120, `bankDescription` 255 (blank bank fields
  are saved as `null`).
- `422` codes: `configuration.baseCurrencyMissing`, `account.unknown`, `account.inactive`,
  `category.unknown`, `category.inactive` and the `transaction.*` codes.

### Transfers

Response (`TransferResponse`): `{ from, to, rate }`. `from` (the `OUTFLOW`) and `to` (the
`INFLOW`) are `TransactionResponse`s with exact amounts; `rate` is `to.amount / from.amount`,
rounded to `rateDecimals`. `{id}` is the id of **either** transaction. There is no list: both
sides appear in `GET /transactions`.

| Method | Path | Body | Notes |
|---|---|---|---|
| `GET` | `/transfers/{id}` | — | Use it for the edit form. |
| `POST` | `/transfers` | `{ fromAccountId, toAccountId, date, description, fromAmount, toAmount, rate?, status }` | `201`. Needs the `Idempotency-Key` header. |
| `PUT` | `/transfers/{id}` | `{ date, description, fromAmount, toAmount, rate?, fromVersion, toVersion }` | Changes the date, the description and the amounts, on both sides. Send all of them (**both** amounts always), with the same rules as when creating. `fromVersion` and `toVersion` are `from.version` and `to.version`. |
| `DELETE` | `/transfers/{id}` | — | `204`. Deletes both transactions, **permanently**: ask the user to confirm. |

- **Amounts:** each in its account's currency. With the same currency show one field and send it
  in both.
- **`rate`** (up to 12 decimals) is optional and only a check: `fromAmount × rate` must be within 1
  unit of the destination currency of `toAmount` (`422 transfer.rateMismatch`). Don't send back the
  `rate` of a response: it is rounded. Leave it out unless the user typed it.
- **No base rate:** never ask for a rate to the base currency in a transfer. When neither account
  is in the base currency, both sides come back with `exchangeRate` `"0"`, meaning "no rate":
  don't show a base-currency amount for them.
- The accounts and the status can't change in `PUT`: to change the accounts, delete the transfer
  and create it again.
- **Status:** each side on its own, with `PATCH /transactions/{id}/status`. If either side is
  `RECONCILED`, or either account is closed, the transfer can't be edited or deleted.
- `422` codes: `configuration.baseCurrencyMissing`, `account.unknown`, `account.inactive`,
  `transaction.reconciled` and the `transfer.*` codes.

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

### Budgets

Response (`BudgetResponse`). Each category is money to receive (`type` `INFLOW`) or to spend
(`OUTFLOW`), with its `amount` in its own `currency`; `baseAmount` is `amount × exchangeRate`, in the user's
base currency, always rounded. The totals are in the base currency too: `totalInflow` and `totalOutflow` are the sums of the
planned amounts, and `balance` is what should be left (in − out, it can be negative). `categories` come
sorted by `fullName` (the category's name after those of its ancestors), so the ones of the same parent
are together: show that name, keep the order and group them by `type`. The progress is the same.

```json
{ "id": 1, "name": "Home", "period": "MONTHLY", "active": true, "version": 0,
  "totalInflow": "900000.0000", "totalOutflow": "20400.0000", "balance": "879600.0000",
  "categories": [
    { "category": { "id": 5, "name": "Gym" }, "fullName": "Health > Gym", "type": "OUTFLOW",
      "currency": { "code": "USD", "name": "US dollar", "symbol": "$" },
      "amount": "40.0000", "exchangeRate": "510.000000", "baseAmount": "20400.0000" },
    { "category": { "id": 9, "name": "Salary" }, "fullName": "Salary", "type": "INFLOW",
      "currency": { "code": "CRC", "name": "Costa Rican colón", "symbol": "₡" },
      "amount": "900000.0000", "exchangeRate": "1.000000", "baseAmount": "900000.0000" } ] }
```

| Method | Path | Body | Notes |
|---|---|---|---|
| `GET` | `/budgets` | — | Paged, sorted by `name` by default. Optional `active` and `name` filters. Amounts and rates are rounded. |
| `GET` | `/budgets/{id}` | — | Exact `amount` and `exchangeRate`: use it for the edit form. |
| `POST` | `/budgets` | `{ name, period, categories: [{ categoryId, type, currencyCode, amount, exchangeRate? }] }` | `201`. At least one category, of any type; `type` and `currencyCode` are required; amounts and rates greater than 0. |
| `PUT` | `/budgets/{id}` | `{ name, period, categories, version }` | Send everything: `categories` **replaces** the whole list. A category's `type` and currency can change. |
| `PATCH` | `/budgets/{id}/active` | `{ active, version }` | Closes (`false`) or reopens (`true`) the budget. |
| `GET` | `/budgets/{id}/progress` | — | `startDate` (`YYYY-MM-DD`, required) and `includeProjected` (default **`false`**, unlike the account balance). |

`GET /budgets/1/progress?startDate=2026-12-15`:

```json
{ "id": 1, "name": "Home", "period": "MONTHLY", "startDate": "2026-12-15", "endDate": "2027-01-14",
  "inflow": { "planned": "900000.0000", "actual": "950000.0000", "remaining": "-50000.0000", "status": "OVER" },
  "outflow": { "planned": "20400.0000", "actual": "20000.0000", "remaining": "400.0000", "status": "UNDER" },
  "balance": { "planned": "879600.0000", "actual": "930000.0000" },
  "categories": [
    { "category": { "id": 5, "name": "Gym" }, "fullName": "Health > Gym", "type": "OUTFLOW",
      "currency": { "code": "USD", "name": "US dollar", "symbol": "$" }, "amount": "40.0000",
      "planned": "20400.0000", "actual": "20000.0000", "remaining": "400.0000", "status": "UNDER" },
    { "category": { "id": 9, "name": "Salary" }, "fullName": "Salary", "type": "INFLOW",
      "currency": { "code": "CRC", "name": "Costa Rican colón", "symbol": "₡" }, "amount": "900000.0000",
      "planned": "900000.0000", "actual": "950000.0000", "remaining": "-50000.0000", "status": "OVER" } ] }
```

- **Period:** one week, month or year from `startDate`; `endDate` is included. Suggest a start date
  (e.g. the 1st of the month) and let the user change it.
- **Currencies:** only `amount` is in the category's `currency` (the plan as the user wrote it). `planned`,
  `actual`, `remaining` and every total are in the base currency.
- **Exchange rate:** show the field, as required, only when the chosen currency isn't the base one;
  otherwise don't send it (the backend uses 1). It is the user's own estimate and never changes by
  itself: a dollar price paid at another rate shows a small difference with the plan.
- **`actual`** is what was spent (`OUTFLOW`: outflows − inflows, so a refund lowers it) or received
  (`INFLOW`: inflows − outflows); it can be negative. Each transaction is converted with its own
  exchange rate. Transfers and initial balances never count. The totals only cover the budget's
  categories: other transactions aren't included.
- **Totals:** `inflow` and `outflow` are separate, and each one is `null` when the budget has no
  categories of that type (don't show it). `balance` is what should be left and what is left (in − out);
  hide it when one of them is `null`.
- **`status`:** `UNDER`, `AT` or `OVER` the planned amount. **`OVER` is bad for an `OUTFLOW` and good for
  an `INFLOW`**: choose the color by `type`. Use it as it comes, don't compare the amounts: they are
  rounded to `amountDecimals`. `remaining` is negative when over the planned amount.
- **Closed categories:** a new one must be open, but one closed later stays in the budget and counts:
  show it in the edit form even if it isn't in the picker.
- **Moved categories:** moving a category under another one of the same budget is allowed; its
  spending counts only once. The budget's next `PUT` answers `422 budget.categoryOverlap` until one
  of them is removed.
- `name` max 120 characters. `422` codes: `configuration.baseCurrencyMissing` (on create),
  `category.unknown`, `category.inactive`, `currency.unknown` and the `budget.*` codes.

### Reports

| Method | Path | Body | Notes |
|---|---|---|---|
| `GET` | `/reports/expenses-by-category` | — | `dateFrom` and `dateTo` (`YYYY-MM-DD`, required, both included), `accountId` (optional) `includeProjected` (default **`false`**, as in budgets) and `includeInactive` (default **`false`**: only open accounts). Not paged. |

`GET /reports/expenses-by-category?dateFrom=2026-12-01&dateTo=2026-12-31`:

```json
{ "dateFrom": "2026-12-01", "dateTo": "2026-12-31",
  "currency": { "code": "CRC", "name": "Costa Rican colón", "symbol": "₡" },
  "total": "143.00", "uncategorized": "7.00",
  "categories": [
    { "id": 5, "name": "Food", "active": true, "spent": "136.00", "children": [
      { "id": 6, "name": "Restaurants", "active": true, "spent": "35.00", "children": [] } ] } ] }
```

- **Every category, at every level, has its own `spent`**, which includes its subcategories. Don't
  add them up: a parent already contains its children, and can be more than their sum (what is
  recorded directly in it). Amounts are rounded to `amountDecimals` after adding.
- **Account filter:** with `accountId` the amounts are in that account's currency; without it, they
  cover all the open accounts in the base currency. Always show the `currency` that comes in the response.
- **Closed accounts** are left out unless `includeInactive=true` (offer it as "Include closed
  accounts"). An account asked for with `accountId` always counts, also closed; the flag is ignored.
  Budgets always count closed accounts, so the same category can show another amount there.
- **`spent`** is outflows − inflows, so a refund lowers it (it can be negative). Transfers and
  initial balances never count.
- **Left out:** categories without expenses in those dates, or with only inflows (e.g. a salary).
  Closed categories with expenses are shown (`active: false`).
- **`uncategorized`** is a last "No category" row, already in `total`; `null` = don't show it.
- **To see a category's transactions:** `GET /transactions` with `categoryId` (or
  `uncategorized=true`), the same dates and `accountId`. That list also has inflows and
  `PROJECTED` transactions, so it can add up to another amount.
- Errors: `404 account.notFound`; without `accountId`, `422 configuration.baseCurrencyMissing`.

### Recurring transactions

Response (`RecurringTransactionResponse`):

```json
{ "id": 3,
  "account": { "id": 1, "name": "Bank",
               "currency": { "code": "CRC", "name": "Costa Rican colón", "symbol": "₡" } },
  "description": "Rent", "type": "OUTFLOW", "amount": "250000.0000",
  "category": { "id": 5, "name": "Home" }, "frequency": "MONTHLY",
  "startDate": "2027-01-31", "endDate": null, "nextDate": "2027-02-28",
  "active": true, "version": 1 }
```

| Method | Path | Body | Notes |
|---|---|---|---|
| `GET` | `/recurring-transactions` | — | Paged, soonest `nextDate` first. Optional filters, all combined: `active`, `accountId`, `description` (part of it, like the name search) and `dueUntil` (`YYYY-MM-DD`: next date up to that day, included; without finished ones). Amounts are rounded. |
| `GET` | `/recurring-transactions/{id}` | — | Exact `amount`: use it for the edit form. |
| `POST` | `/recurring-transactions` | `{ accountId, description, type, amount, categoryId?, frequency, startDate, endDate? }` | `201`. The account must be open. |
| `PUT` | `/recurring-transactions/{id}` | `{ description, type, amount, categoryId?, frequency, startDate, endDate?, version }` | Send all fields: a missing optional field is cleared. The account can't change. |
| `PATCH` | `/recurring-transactions/{id}/active` | `{ active, version }` | Closes (`false`) or reopens (`true`) the rule. |
| `POST` | `/recurring-transactions/{id}/transactions` | `{ amount?, exchangeRate?, version }` | `201` with the created `TransactionResponse`. Needs the `Idempotency-Key` header. Saves the transaction of `nextDate` as `PROJECTED` and moves the rule to its following date. |
| `POST` | `/recurring-transactions/{id}/skip` | `{ version }` | Moves the rule to its following date without creating anything. Returns the rule. |

- **Due list:** `GET /recurring-transactions?active=true&dueUntil=<today>`, with "save" and "skip" on
  each row. A rule that is several dates behind is saved or skipped once per date. The user can
  also save future dates early, to plan ahead.
- **After saving, reload the rule:** its `version` and `nextDate` changed, and the next save needs the
  new version. A retry with the same `Idempotency-Key` (and the old version) returns the same
  transaction and doesn't move the rule again.
- **`amount`** when saving is only for that transaction (e.g. this month's electricity bill); leave
  it out to use the rule's. **`exchangeRate`:** ask for it, as required, only when the account's
  currency isn't the base currency.
- The created transaction is a normal one: when it happens, change its status to `PENDING`. Editing
  or closing the rule doesn't change it, and it has no link back to the rule.
- **`endDate`** is optional ("repeats until I stop it" when empty) and included. After the last date
  `nextDate` is `null`: show the rule as "Finished". A later `endDate` (or none) continues it.
- **Dates** are counted from `startDate`: a monthly rule from the 31st uses the last day of shorter
  months. Changing `startDate` **restarts** the rule from it: warn the user, since dates already saved
  could come again. Changing only `frequency` continues from the current `nextDate`.
- **Closed account or category:** the rule stays, but saving answers `422 account.inactive` or
  `category.inactive`: offer to edit the rule (another category) or close it.
- `description` max 255 characters. `422` codes: `account.unknown`, `account.inactive`,
  `category.unknown`, `category.inactive`, the `recurringTransaction.*` codes and, when saving,
  `configuration.baseCurrencyMissing` and `transaction.exchangeRateRequired`.

### Import

Loads an account's transactions from a file, in two steps.

**1. Preview:** `POST /accounts/{id}/imports/preview`, as `multipart/form-data` with `file` (max 1 MB)
and `format`: `BAC` (Costa Rica, the statement in `.xls`) or `CUSTOM` (below). It saves nothing. Don't
set the `Content-Type` by hand: the browser adds it from the `FormData`.

```json
{ "rows": [
  { "status": "MATCHED", "date": "2026-12-02", "description": "DLC*UBER EATS SAN JOSE",
    "type": "OUTFLOW", "amount": "15270.0800", "exchangeRate": null, "category": null,
    "bankReference": "120100000", "bankDescription": "DLC*UBER EATS SAN JOSE",
    "transactionId": 7,
    "matches": [ { "id": 7, "date": "2026-12-01", "description": "Uber Eats",
                   "category": { "id": 5, "name": "Express" }, "status": "PENDING",
                   "transferTransactionId": null } ] } ] }
```

- `status`: `NEW` (it will be created), `MATCHED` (the user probably recorded it already:
  `transactionId` is the suggested one) or `IMPORTED` (already imported: show it disabled).
- `matches` are all the transactions the row can be, the most likely first (also for a `NEW` row, when
  another row fits it better). Let the user choose another one, or none to create it.

**2. Save:** `POST /accounts/{id}/imports` with the rows the user confirmed. All or none are saved.

```json
{ "exchangeRate": "510.25",
  "rows": [ { "date": "2026-12-02", "description": "Uber Eats", "type": "OUTFLOW",
              "amount": "15270.0800", "exchangeRate": null, "categoryId": 5,
              "bankReference": "120100000", "bankDescription": "DLC*UBER EATS SAN JOSE",
              "transactionId": null } ] }
```

Answers `{ "created": 10, "matched": 4, "skipped": 0 }`.

- **Leave out** the rows the user doesn't want. `transactionId` set = it is that transaction; `null` =
  create it.
- The user can edit `description`, `categoryId` and `exchangeRate` of a new row. **Send the other fields
  exactly as they came:** they tell the bank's movements apart. A category is optional; offer only open
  ones.
- **A matched transaction** keeps its own date, description, category and rate; it only gets the
  bank's data and the status `RECONCILED`. New ones are `RECONCILED` too.
- **`exchangeRate`:** ask for one for the whole file, as required, only when the account's currency isn't
  the base currency; a row's own rate wins.
- **Transfers and card payments** not recorded yet come as `NEW`: warn the user to leave them out and
  record the transfer, or they count as an expense. A recorded transfer is matched like any other
  transaction (`transferTransactionId` isn't `null`), one side in each account's file.
- **Safe to retry** (no `Idempotency-Key`): rows already imported are skipped and counted in
  `skipped`, also when two files overlap.
- `422` codes: `account.inactive`, the `import.*` codes and, when saving, `category.unknown`,
  `category.inactive`, `configuration.baseCurrencyMissing` and `transaction.exchangeRateRequired`. A
  file over 1 MB is `413 request.invalid`.

**The `CUSTOM` format** is a CSV, separated by commas or semicolons (Excel's in Spanish), with the
column names in the first line, in any order. Offer it as a template to download:

```csv
date,description,type,amount,exchangeRate,category,bankReference,bankDescription
2026-12-01,Uber Eats,OUTFLOW,15270.08,,Comida > Express,120100000,DLC*UBER EATS SAN JOSE
2026-12-15,Salary,INFLOW,500000,,,,
```

`date` (`YYYY-MM-DD`), `description`, `type` (`INFLOW` or `OUTFLOW`) and `amount` are required. Numbers have
a decimal **point** and no thousands separator. `category` is the path of an open category from its
root. Without `bankDescription`, the description is used.

### Configuration

The user's settings, as `{ name, value, description, version }` with `value` as text and an
optional `description` written by the user (`null` when not given). Known names:

- `baseCurrency` — ISO 4217 code of the user's base currency (pick it from `GET /currencies`).
  **No default.** It is set once, as part of signup: if `GET /configuration` has no
  `baseCurrency`, ask for it before anything else and `POST` it. It **can't be changed** yet
  (`422 configuration.alreadySet`); a future feature will allow it. Endpoints that need it
  (transactions, budgets) answer `422 configuration.baseCurrencyMissing` while it is missing.
- `amountDecimals` — decimals of the amounts and balances in responses: `"0"` to `"4"`. Not set = 4.
- `rateDecimals` — decimals of the exchange rates in responses: `"0"` to `"6"`. Not set = 6. With
  few decimals a small rate looks like zero (`0.001950` with 2 decimals is `0.00`): warn the user.

The decimals settings are optional and can be changed. They only affect what is shown, never what
is stored or calculated.

| Method | Path | Body | Notes |
|---|---|---|---|
| `GET` | `/configuration` | — | The user's stored settings, sorted by name: a plain array, **not paged**. `[]` = signup not finished. |
| `POST` | `/configuration` | `{ name, value, description? }` | `201`. Sets a setting for the first time. `422`: `configuration.unknown`, `configuration.alreadySet`, `configuration.invalidValue`, `currency.unknown`. `name` max 100 characters, `value` max 500, `description` max 255 (blank is saved as `null`). |
| `PUT` | `/configuration/{name}` | `{ value, description?, version }` | Changes a setting already set (`404 configuration.notFound` otherwise). Not for `baseCurrency` (`422 configuration.alreadySet`). |

```json
[ { "name": "baseCurrency", "value": "USD", "description": "Main currency", "version": 0 } ]
```
