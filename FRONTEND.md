# mybudget — notes for the frontend

Decisions and hints from the backend that the frontend project (React + TypeScript + Capacitor)
must take into account. This file is the starting point for that project; keep it updated
as backend features are built.

## API basics

- Base URL: `http://localhost:8081/api/v1/...` (local). Endpoints are defined feature by
  feature; none exist yet.
- CORS allows: `http://localhost:5173` (Vite dev server), `capacitor://localhost`,
  `https://localhost`, `http://localhost`.
- **No authentication yet.** The backend uses one hardcoded user. Login (JWT + rotating
  refresh token) will come with the future `auth-server`; plan for adding an
  `Authorization` header later.
- JSON field names are camelCase (e.g. `exchangeRate`, `createdAt`).
- **Errors** follow RFC 9457 Problem Details (`application/problem+json` with `type`,
  `title`, `status`, `detail`). Statuses to handle:
  - `404` — not found (also when the resource belongs to another user).
  - `409` — optimistic lock conflict: someone else changed the data (see *Updates*).
  - `422` — business rule broken; show `detail` to the user.
- **Pagination** uses Spring `Pageable`: query params `page` (from 0), `size` (default 20,
  max 100) and `sort` (e.g. `sort=date,desc`).

## Creating and updating

- **Idempotency:** creating a transaction or a transfer requires an `Idempotency-Key` header
  with a UUID (`crypto.randomUUID()`). Generate it **once per user action** and send the same
  key on every retry of that action; a new action gets a new key. A retry with the same key
  returns the already-created transaction instead of a duplicate.
- **Updates (optimistic locking):** editable resources have a `version` number. Send back
  the `version` you loaded. If the API answers `409`, the data changed elsewhere: reload it
  and let the user retry.

## Money and dates

- Amounts are decimals with a currency code. **Never do money math with JavaScript `number`
  floats**; use a decimal library or integer minor units.
- Each transaction amount is in its account's currency, plus the `exchangeRate` to the
  user's base currency. The base currency is a user setting (default `USD`).
- Available currencies: `CRC`, `USD`, `MXN`.
- A transaction's `date` is date-only (`YYYY-MM-DD`), no time and no time zone: don't convert
  it with `new Date()` (it shifts days by time zone). Timestamps (`createdAt`, `updatedAt`)
  are UTC.

## Domain rules that affect the UI

- **Accounts:** types `BANK`, `CREDIT_CARD`, `CASH`. `bank` is optional (cash has none).
  Accounts are closed with `active = false`, not deleted.
- **Transactions:** `amount` is **always positive**; `type` is `INFLOW` (money in) or `OUTFLOW`
  (money out). The UI decides signs and colors.
- **Statuses:** `INITIAL` (account's initial balance), `PROJECTED` (planned), `PENDING`
  (happened, not yet in the bank), `RECONCILED` (confirmed with the bank statement).
  `RECONCILED` transactions can't be deleted.
- **Balances** come from the backend, never computed or stored by the client:
  - current balance (main): `RECONCILED` + `PENDING`
  - bank balance: `RECONCILED` only
  - projected balance: all statuses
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
