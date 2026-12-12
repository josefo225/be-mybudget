# mybudget — backend

Personal finance REST API (Java 25, Spring Boot 4, Gradle with version catalog, PostgreSQL).

## Main principles (always apply)

1. **Keep it simple.** Before proposing any solution, check it against this principle first.
   Pick the simplest option that works: no extra layers, no interfaces with a single
   implementation, no abstractions or tooling "for later". If a more complex option seems
   necessary, explain why the simple one is not enough.
2. **Work by features.** All work is organized as features listed in [FEATURES.md](FEATURES.md).
   - Work on **one feature at a time**.
   - If a new feature is discovered during a session, add it to `FEATURES.md` (backlog)
     and to the session's todo list. Do not start it until the current one is finished.

## Working rules

- **Approval before any file change.** Before creating or modifying any file, describe what
  will be done. For several changes, give a numbered task list. Implement only after the user
  approves it. Unrelated or additional changes found along the way need a new approval.

- **One branch per feature.** Never work on `main`. Before starting a new feature, check
  whether `main` has changes to pull from `origin`; if it does, ask the user before pulling.
  Then suggest a branch name (`feature/NNN-short-name`, numbered in sequence) and ask the
  user to confirm it. Once confirmed, create the branch from `main` and do all the feature's
  work there.

- **Git responsibilities.** Never commit: commits are the user's responsibility. Pushing and
  creating pull requests are Claude's, only when the user asks:
  - Push only what the user has committed; if there are uncommitted changes, warn before pushing.
  - Never force-push and never push to `main`; only feature branches.
  - Create PRs against `main` with a summary and test plan. Never merge them.

- **Temporary fixes are hardcoded** with a `TEMPORARY:` comment that explains what replaces
  them and when. Configuration properties and environment variables are only for settings
  that will stay.

## Project decisions

- **App name:** `mybudget`. Base package `com.shk.mybudget`, organized by layer:
  `config/`, `controller/`, `service/`, `repository/`, `entity/`, `dto/`, `exception/`.
- **Language:** everything in code is English (names, comments, SQL, messages).
- **API:** versioned under `/api/v1/...`, thin controllers, business logic in services,
  errors as RFC 9457 Problem Details, pagination with `Pageable`.
- **Errors:** `ResourceNotFoundException` → 404 (also when the resource belongs to another
  user), `BusinessRuleException` → 422, optimistic lock conflict → 409. Reuse these; don't
  create new exception types unless a new status is needed.
- **Mapping and docs:** DTOs are mapped to/from entities with MapStruct. OpenAPI/Swagger UI
  comes from springdoc.
- **Money:** `BigDecimal` / `NUMERIC(19,4)` with a currency code. Never `float` or `double`.
  Exchange rates are `NUMERIC(19,6)`. Each transaction amount is in its account's currency,
  plus the exchange rate to the user's base currency.
- **Base currency:** per user, stored in their `configuration`. The property
  `mybudget.default-base-currency` is only the default for a user who hasn't set one.
- **Transactions:** `amount` is always positive; `type` is `INFLOW` (money into the account) or
  `OUTFLOW` (money out). Never use signed amounts or CREDIT/DEBIT names. The UI decides how to
  display them.
- **Statuses:** `PROJECTED` (planned, not happened yet), `PENDING` (happened, not yet in the
  bank), `RECONCILED` (confirmed against the bank statement). A trigger blocks deleting
  `RECONCILED` transactions. INITIAL for the initial balance of the account.
- **Balances:** never stored; always derived as inflows − outflows, the same formula for every
  account type. The main balance is the **current balance** (`RECONCILED` + `PENDING`). Also
  available: **bank balance** (`RECONCILED` only) and **projected balance** (all statuses).
- **Credit card accounts:** same formula, so their balance goes negative = debt owed (UI shows
  it as "owed"). A card purchase is an `OUTFLOW` and counts as an expense. Paying the card
  is a **transfer** (bank `OUTFLOW` → card `INFLOW`), never an expense, so spending isn't
  counted twice.
- **Optimistic locking:** `version` column (`@Version`) on `account`, `category`, `budget`,
  `transaction` and `configuration`.
- **Idempotency:** creating transactions and transfers requires an `Idempotency-Key` header,
  so client retries never create duplicates.
- **Dates and time:** timestamps are `TIMESTAMPTZ` stored in UTC. A transaction's date is a
  `DATE` (no time).
- **Database:** PostgreSQL, schema `mybudget`. No Flyway or Liquibase: the whole schema
  lives in one script, `sql/script.sql`, edited in place. Hibernate runs with
  `ddl-auto=validate`. Same server and same database as the future `auth` schema, with a
  single database user. Locally, PostgreSQL runs in Docker via `compose.yaml`.
- **Ownership:** `user_id UUID` is on `account`, `category`, `budget` and `configuration`. Each
  user has their own accounts, categories, budgets and settings (configuration name is unique
  per user). Transactions and transfers belong to the user through
  their account and have no `user_id` column.
- **Security:** none for now. The API is called directly. The current user comes from a
  single `CurrentUser` component that returns a hardcoded temporary UUID. When security is
  added, only that component changes. Do not expose the API publicly in this state.
- **Auth (future feature):** a separate `auth-server` subproject, not created yet. Simple
  login, no social login. Its tables will be in their own `auth` schema in the same
  database, with their own script. Do not add foreign keys from `mybudget` tables to `auth` tables.
- **Testing:** all generated code must have **unit tests** (JUnit 5 + Mockito). A unit test
  is simple and checks only the class under test; every dependency is mocked. Classes with no
  logic (records, DTOs, exception classes that only hold a message) don't need their own test.
  Integration tests (whole system, Testcontainers + PostgreSQL) are a future feature and are
  not written for now.
- **Frontend:** separate project (React + TypeScript + Capacitor). Not part of this repo.
